'use strict';

/**
 * ProcureFlow mock payment gateway.
 *
 * This is deliberately a separate process from the core backend: it behaves like a third-party
 * bank/payment provider. Instructions arrive over authenticated HTTP, results are delivered later as
 * HMAC-SHA256 signed callbacks, and the core can query the same gateway for active reconciliation.
 *
 * Demo-only payee account suffix behaviour:
 *   0000 / anything else : SUCCESS, callback delivered after CALLBACK_DELAY_MS
 *   8888                  : first attempt FAILED (CHANNEL_BUSY), second+ attempt SUCCESS
 *   9999                  : every attempt FAILED (ACCOUNT_INVALID, permanent simulation)
 *   7777                  : gateway succeeds internally but drops the callback -> core must discover by reconciliation
 */

const http = require('node:http');
const crypto = require('node:crypto');

function createGateway(options = {}) {
  const config = {
    apiKey: options.apiKey || process.env.MOCK_API_KEY || 'procureflow-gateway-key',
    callbackSecret: options.callbackSecret || process.env.PAYMENT_CALLBACK_SECRET || 'procureflow-callback-secret-change-me',
    callbackUrl: options.callbackUrl || process.env.CORE_CALLBACK_URL || 'http://localhost:8080/api/payments/callbacks/payment',
    callbackDelayMs: numberOption(options.callbackDelayMs, process.env.CALLBACK_DELAY_MS, 1200),
    callbackMaxAttempts: numberOption(options.callbackMaxAttempts, process.env.CALLBACK_MAX_ATTEMPTS, 5),
    duplicateDelivery: boolOption(options.duplicateDelivery, process.env.MOCK_DUPLICATE_DELIVERY, false),
    fetchImpl: options.fetchImpl || globalThis.fetch,
    logger: options.logger || console,
  };
  const payments = new Map();
  const timers = new Set();

  function log(...args) {
    config.logger.log(new Date().toISOString(), '[mock-payment]', ...args);
  }

  function schedule(fn, delay) {
    const timer = setTimeout(() => {
      timers.delete(timer);
      Promise.resolve(fn()).catch((error) => log('scheduled task error:', error.message));
    }, delay);
    if (typeof timer.unref === 'function') {
      timer.unref();
    }
    timers.add(timer);
  }

  function publicPayment(record) {
    return {
      paymentNo: record.paymentNo,
      requestNo: record.requestNo,
      amount: record.amount,
      payeeName: record.payeeName,
      payeeBank: record.payeeBank,
      payeeAccountMasked: maskAccount(record.payeeAccount),
      attemptNo: record.attemptNo,
      status: record.status,
      eventId: record.eventId ?? null,
      failureCode: record.failureCode ?? null,
      failureReason: record.failureReason ?? null,
      occurredAt: record.occurredAt ?? null,
      callbackDelivered: record.callbackDelivered,
    };
  }

  function decideOutcome(record) {
    const account = String(record.payeeAccount || '');
    if (account.endsWith('9999')) {
      return { status: 'FAILED', failureCode: 'ACCOUNT_INVALID', failureReason: '收款账号校验失败（模拟永久失败）' };
    }
    if (account.endsWith('8888') && record.attemptNo === 1) {
      return { status: 'FAILED', failureCode: 'CHANNEL_BUSY', failureReason: '银行通道繁忙，请稍后重试（模拟临时失败）' };
    }
    return { status: 'SUCCESS', failureCode: null, failureReason: null };
  }

  function startAttempt(record, attemptNo, requestNo, amount) {
    record.attemptNo = attemptNo;
    record.requestNo = requestNo;
    record.amount = amount;
    record.status = 'PROCESSING';
    record.eventId = null;
    record.failureCode = null;
    record.failureReason = null;
    record.occurredAt = null;
    record.callbackDelivered = false;
    record.callbackSuppressed = false;
    const outcome = decideOutcome(record);
    const delay = config.callbackDelayMs;
    schedule(() => {
      // The result becomes queryable even when the callback is intentionally suppressed.
      record.status = outcome.status;
      record.eventId = `evt_${crypto.randomUUID()}`;
      record.failureCode = outcome.failureCode;
      record.failureReason = outcome.failureReason;
      record.occurredAt = new Date().toISOString();
      if (String(record.payeeAccount || '').endsWith('7777')) {
        record.callbackSuppressed = true;
        log(`callback suppressed for ${record.paymentNo} attempt ${record.attemptNo}; status=${record.status}; reconciliation should find it`);
        return undefined;
      }
      return deliverCallback(record);
    }, delay);
    log(`accepted ${record.paymentNo} attempt=${attemptNo} mode=${modeFor(record)}`);
  }

  function modeFor(record) {
    const account = String(record.payeeAccount || '');
    if (account.endsWith('9999')) return 'FAIL_PERMANENT';
    if (account.endsWith('8888')) return record.attemptNo === 1 ? 'FAIL_FIRST_THEN_SUCCESS' : 'SUCCESS_AFTER_RETRY';
    if (account.endsWith('7777')) return 'SUCCESS_WITH_LOST_CALLBACK';
    return 'SUCCESS';
  }

  async function deliverCallback(record, attempt = 1) {
    const payload = {
      eventId: record.eventId,
      eventType: 'PAYMENT_RESULT',
      paymentNo: record.paymentNo,
      requestNo: record.requestNo,
      status: record.status,
      amount: record.amount,
      attemptNo: record.attemptNo,
      failureCode: record.failureCode ?? null,
      failureReason: record.failureReason ?? null,
      occurredAt: record.occurredAt,
    };
    const rawBody = JSON.stringify(payload);
    const timestamp = String(Date.now());
    const signature = sign(timestamp, rawBody, config.callbackSecret);
    try {
      const response = await config.fetchImpl(config.callbackUrl, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'X-Mock-Signature': signature,
          'X-Mock-Timestamp': timestamp,
          'X-Callback-Event-Id': record.eventId,
        },
        body: rawBody,
        signal: AbortSignal.timeout(6000),
      });
      const text = await response.text().catch(() => '');
      if (response.ok) {
        record.callbackDelivered = true;
        log(`callback delivered ${record.eventId} for ${record.paymentNo} attempt=${attempt} status=${response.status}`);
        if (config.duplicateDelivery && attempt === 1) {
          // Optional demo mode: deliver the exact same event and signature twice to show consumer idempotency.
          schedule(() => deliverCallback(record, 1).catch(() => undefined), 300);
        }
        return true;
      }
      log(`callback rejected HTTP ${response.status} for ${record.paymentNo}: ${text.slice(0, 180)}`);
    } catch (error) {
      log(`callback transport error for ${record.paymentNo} attempt=${attempt}: ${error.message}`);
    }
    if (attempt < config.callbackMaxAttempts) {
      schedule(() => deliverCallback(record, attempt + 1).catch(() => undefined), 600 * attempt);
    } else {
      log(`callback delivery exhausted for ${record.paymentNo}; active reconciliation will compensate`);
    }
    return false;
  }

  async function handleSubmit(body) {
    const { paymentNo, requestNo, amount, payeeName, payeeBank, payeeAccount, attemptNo } = body || {};
    if (typeof paymentNo !== 'string' || !paymentNo.trim()) return { status: 400, body: { error: 'paymentNo is required' } };
    if (!Number.isInteger(attemptNo) || attemptNo < 1) return { status: 400, body: { error: 'attemptNo must be a positive integer' } };
    if (!(typeof amount === 'number' && Number.isFinite(amount) && amount > 0)) return { status: 400, body: { error: 'amount must be positive' } };
    if (typeof payeeAccount !== 'string' || !payeeAccount.trim()) return { status: 400, body: { error: 'payeeAccount is required' } };
    const existing = payments.get(paymentNo);
    if (!existing) {
      const record = {
        paymentNo, requestNo, amount, payeeName, payeeBank, payeeAccount,
        attemptNo: 0, status: 'PROCESSING', eventId: null, failureCode: null, failureReason: null,
        occurredAt: null, callbackDelivered: false, callbackSuppressed: false,
      };
      payments.set(paymentNo, record);
      startAttempt(record, attemptNo, requestNo, amount);
      return { status: 202, body: { paymentNo, status: 'PROCESSING', message: 'payment instruction accepted' } };
    }
    if (attemptNo < existing.attemptNo) {
      return { status: 200, body: { paymentNo, status: existing.status, message: 'stale attempt ignored idempotently' } };
    }
    if (attemptNo === existing.attemptNo) {
      const message = existing.status === 'PROCESSING' ? 'instruction already processing, idempotent replay' : 'attempt already finished, idempotent replay';
      return { status: existing.status === 'PROCESSING' ? 202 : 200, body: { paymentNo, status: existing.status, message } };
    }
    if (existing.status === 'PROCESSING') {
      return { status: 409, body: { error: 'a previous attempt is still processing; retry is not allowed yet' } };
    }
    if (existing.status === 'SUCCESS') {
      return { status: 200, body: { paymentNo, status: 'SUCCESS', message: 'payment already succeeded; duplicate debit prevented' } };
    }
    if (existing.status === 'FAILED' && attemptNo === existing.attemptNo + 1) {
      startAttempt(existing, attemptNo, requestNo, amount);
      return { status: 202, body: { paymentNo, status: 'PROCESSING', message: 'retry instruction accepted' } };
    }
    return { status: 409, body: { error: `invalid attempt transition from ${existing.attemptNo} to ${attemptNo}` } };
  }

  async function handleQuery(paymentNo) {
    const record = payments.get(paymentNo);
    if (!record) return { status: 404, body: { error: 'payment not found' } };
    return {
      status: 200,
      body: {
        paymentNo: record.paymentNo,
        status: record.status,
        attemptNo: record.attemptNo,
        eventId: record.eventId ?? null,
        failureCode: record.failureCode ?? null,
        failureReason: record.failureReason ?? null,
        occurredAt: record.occurredAt ?? null,
      },
    };
  }

  async function handler(req, res) {
    try {
      const url = new URL(req.url, 'http://localhost');
      if (req.method === 'GET' && url.pathname === '/health') {
        return send(res, 200, { status: 'UP', service: 'mock-payment-gateway', time: new Date().toISOString() });
      }
      if (!authorized(req)) {
        return send(res, 401, { error: 'invalid or missing X-Api-Key' });
      }
      if (req.method === 'GET' && url.pathname === '/payments') {
        return send(res, 200, { items: Array.from(payments.values()).map(publicPayment) });
      }
      if (req.method === 'POST' && url.pathname === '/payments') {
        const body = await readJson(req);
        const result = await handleSubmit(body);
        return send(res, result.status, result.body);
      }
      const match = url.pathname.match(/^\/payments\/([A-Za-z0-9_-]+)$/);
      if (req.method === 'GET' && match) {
        const result = await handleQuery(decodeURIComponent(match[1]));
        return send(res, result.status, result.body);
      }
      return send(res, 404, { error: 'not found' });
    } catch (error) {
      if (error.code === 'PAYLOAD_TOO_LARGE' || error.code === 'INVALID_JSON') {
        return send(res, error.code === 'PAYLOAD_TOO_LARGE' ? 413 : 400, { error: error.message });
      }
      log('unhandled error:', error.stack || error.message);
      return send(res, 500, { error: 'internal gateway error' });
    }
  }

  function authorized(req) {
    const supplied = req.headers['x-api-key'];
    if (typeof supplied !== 'string') return false;
    const a = Buffer.from(supplied);
    const b = Buffer.from(config.apiKey);
    return a.length === b.length && crypto.timingSafeEqual(a, b);
  }

  const server = http.createServer((req, res) => {
    handler(req, res).catch((error) => {
      log('handler failure:', error.stack || error.message);
      if (!res.headersSent) send(res, 500, { error: 'internal gateway error' });
    });
  });

  return {
    server,
    config,
    payments,
    handleSubmit,
    handleQuery,
    deliverCallback,
    close() {
      for (const timer of timers) clearTimeout(timer);
      timers.clear();
      return new Promise((resolve) => server.close(() => resolve()));
    },
    waitForTimers() {
      return Promise.all(Array.from(timers).map((timer) => new Promise((resolve) => timer.unref && resolve())));
    },
  };
}

function numberOption(primary, fallback, defaultValue) {
  const value = primary ?? fallback ?? defaultValue;
  const parsed = Number(value);
  return Number.isFinite(parsed) && parsed >= 0 ? parsed : defaultValue;
}

function boolOption(primary, fallback, defaultValue) {
  const value = primary ?? fallback;
  if (value === undefined) return defaultValue;
  return String(value).toLowerCase() === 'true';
}

function maskAccount(account) {
  const value = String(account || '');
  return value.length <= 4 ? '****' : `${'*'.repeat(Math.max(4, value.length - 4))}${value.slice(-4)}`;
}

function sign(timestamp, rawBody, secret) {
  return crypto.createHmac('sha256', secret).update(`${timestamp}.`).update(rawBody).digest('hex');
}

function send(res, status, body) {
  const payload = JSON.stringify(body);
  res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8', 'Content-Length': Buffer.byteLength(payload) });
  res.end(payload);
}

function readJson(req) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let size = 0;
    req.on('data', (chunk) => {
      size += chunk.length;
      if (size > 1024 * 1024) {
        const error = new Error('request body is too large');
        error.code = 'PAYLOAD_TOO_LARGE';
        reject(error);
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => {
      if (size === 0) return resolve({});
      try {
        resolve(JSON.parse(Buffer.concat(chunks).toString('utf8')));
      } catch {
        const error = new Error('request body must be valid JSON');
        error.code = 'INVALID_JSON';
        reject(error);
      }
    });
    req.on('error', reject);
  });
}

if (require.main === module) {
  const gateway = createGateway();
  const port = Number(process.env.PORT || 8090);
  gateway.server.listen(port, '0.0.0.0', () => {
    console.log(new Date().toISOString(), `[mock-payment] listening on :${port}; callback -> ${gateway.config.callbackUrl}`);
  });
  const shutdown = async () => {
    await gateway.close();
    process.exit(0);
  };
  process.on('SIGINT', shutdown);
  process.on('SIGTERM', shutdown);
}

module.exports = { createGateway, sign, maskAccount };
