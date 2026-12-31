'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { createGateway, sign } = require('./server');

const quietLogger = { log() {} };

function instruction(paymentNo, account, attemptNo = 1) {
  return {
    paymentNo,
    requestNo: 'PR20261231000001',
    amount: 1500,
    payeeName: '测试供应商',
    payeeBank: '测试银行',
    payeeAccount: account,
    attemptNo,
  };
}

test('signed callback is delivered after async processing and query exposes terminal state', async () => {
  const deliveries = [];
  const gateway = createGateway({
    callbackDelayMs: 5,
    logger: quietLogger,
    fetchImpl: async (url, init) => {
      deliveries.push({ url, init });
      return { ok: true, status: 200, text: async () => 'ok' };
    },
  });
  try {
    const accepted = await gateway.handleSubmit(instruction('PAY-TEST-1', '6222020202020000'));
    assert.equal(accepted.status, 202);
    assert.equal(accepted.body.status, 'PROCESSING');
    await new Promise((resolve) => setTimeout(resolve, 40));
    assert.equal(deliveries.length, 1);
    const { init } = deliveries[0];
    const expected = sign(init.headers['X-Mock-Timestamp'], init.body, gateway.config.callbackSecret);
    assert.equal(init.headers['X-Mock-Signature'], expected);
    const payload = JSON.parse(init.body);
    assert.equal(payload.status, 'SUCCESS');
    assert.equal(payload.attemptNo, 1);
    assert.equal(payload.amount, 1500);
    assert.ok(payload.eventId.startsWith('evt_'));
    const queried = await gateway.handleQuery('PAY-TEST-1');
    assert.equal(queried.body.status, 'SUCCESS');
    assert.equal(queried.body.eventId, payload.eventId);
  } finally {
    await gateway.close();
  }
});

test('account ending 8888 fails first attempt then succeeds after retry; duplicate attempt is idempotent', async () => {
  const deliveries = [];
  const gateway = createGateway({
    callbackDelayMs: 5,
    logger: quietLogger,
    fetchImpl: async (url, init) => {
      deliveries.push(JSON.parse(init.body));
      return { ok: true, status: 200, text: async () => 'ok' };
    },
  });
  try {
    await gateway.handleSubmit(instruction('PAY-TEST-2', '6222020202028888', 1));
    await new Promise((resolve) => setTimeout(resolve, 30));
    assert.equal(deliveries.length, 1);
    assert.equal(deliveries[0].status, 'FAILED');
    assert.equal(deliveries[0].failureCode, 'CHANNEL_BUSY');
    const replay = await gateway.handleSubmit(instruction('PAY-TEST-2', '6222020202028888', 1));
    assert.equal(replay.status, 200);
    assert.equal(deliveries.length, 1);
    const retry = await gateway.handleSubmit(instruction('PAY-TEST-2', '6222020202028888', 2));
    assert.equal(retry.status, 202);
    await new Promise((resolve) => setTimeout(resolve, 30));
    assert.equal(deliveries.length, 2);
    assert.equal(deliveries[1].status, 'SUCCESS');
    assert.equal(deliveries[1].attemptNo, 2);
    const duplicateAfterSuccess = await gateway.handleSubmit(instruction('PAY-TEST-2', '6222020202028888', 3));
    assert.equal(duplicateAfterSuccess.status, 200);
    assert.equal(duplicateAfterSuccess.body.status, 'SUCCESS');
  } finally {
    await gateway.close();
  }
});

test('account ending 7777 suppresses callback but query reports SUCCESS for reconciliation', async () => {
  let delivered = 0;
  const gateway = createGateway({
    callbackDelayMs: 5,
    logger: quietLogger,
    fetchImpl: async () => {
      delivered += 1;
      return { ok: true, status: 200, text: async () => 'ok' };
    },
  });
  try {
    await gateway.handleSubmit(instruction('PAY-TEST-3', '6222020202027777'));
    await new Promise((resolve) => setTimeout(resolve, 30));
    assert.equal(delivered, 0);
    const queried = await gateway.handleQuery('PAY-TEST-3');
    assert.equal(queried.body.status, 'SUCCESS');
    assert.ok(queried.body.eventId);
  } finally {
    await gateway.close();
  }
});

test('account ending 9999 fails every attempt and unknown payments return NOT_FOUND', async () => {
  const gateway = createGateway({
    callbackDelayMs: 5,
    logger: quietLogger,
    fetchImpl: async () => ({ ok: true, status: 200, text: async () => 'ok' }),
  });
  try {
    assert.equal((await gateway.handleQuery('missing')).status, 404);
    await gateway.handleSubmit(instruction('PAY-TEST-4', '6222020202029999', 1));
    await new Promise((resolve) => setTimeout(resolve, 30));
    assert.equal((await gateway.handleQuery('PAY-TEST-4')).body.status, 'FAILED');
    assert.equal((await gateway.handleQuery('PAY-TEST-4')).body.failureCode, 'ACCOUNT_INVALID');
    await gateway.handleSubmit(instruction('PAY-TEST-4', '6222020202029999', 2));
    await new Promise((resolve) => setTimeout(resolve, 30));
    assert.equal((await gateway.handleQuery('PAY-TEST-4')).body.attemptNo, 2);
    assert.equal((await gateway.handleQuery('PAY-TEST-4')).body.status, 'FAILED');
  } finally {
    await gateway.close();
  }
});
