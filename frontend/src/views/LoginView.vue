<template>
  <div class="login-page">
    <div class="login-shell">
      <section class="brand-panel">
        <div class="brand-glow brand-glow-one"></div>
        <div class="brand-glow brand-glow-two"></div>
        <div class="brand-top">
          <div class="brand-mark">
            <svg viewBox="0 0 64 64" aria-hidden="true">
              <path d="M18 19h17.5c7 0 12.5 4.9 12.5 11.5S42.5 42 35.5 42H27v7h-9V19zm9 8v7h8c2.3 0 4-1.5 4-3.5S37.3 27 35 27h-8z" fill="currentColor" />
            </svg>
          </div>
          <div>
            <div class="brand-name">ProcureFlow</div>
            <div class="brand-caption">企业采购审批与对公付款平台</div>
          </div>
        </div>

        <div class="brand-copy">
          <div class="brand-eyebrow">PROCUREMENT · APPROVAL · PAYMENT</div>
          <h1>让每一笔采购，<br /><span>清晰可见、有迹可循。</span></h1>
          <p>从申请提交到回执对账，把分级审批、资金安全与审计追溯放进同一条流畅的业务链路。</p>
        </div>

        <div class="flow-preview">
          <div v-for="(step, index) in flowSteps" :key="step.title" class="flow-step">
            <div class="flow-index">{{ String(index + 1).padStart(2, '0') }}</div>
            <div class="flow-icon"><component :is="step.icon" /></div>
            <div class="flow-text">
              <div class="flow-title">{{ step.title }}</div>
              <div class="flow-desc">{{ step.desc }}</div>
            </div>
            <CheckCircleFilled v-if="index < 3" class="flow-check" />
          </div>
        </div>

        <div class="brand-foot">
          <span><SafetyCertificateOutlined /> 规则快照隔离在途申请</span>
          <span><ThunderboltOutlined /> 签名回调 + 幂等入账</span>
          <span><AuditOutlined /> 全链路审计留痕</span>
        </div>
      </section>

      <section class="form-panel">
        <div class="form-inner">
          <div class="welcome-tag">WELCOME BACK</div>
          <h2>登录 ProcureFlow</h2>
          <p class="welcome-desc">使用企业账号进入你的采购协同工作台</p>

          <a-alert v-if="error" :message="error" type="error" show-icon class="login-error" />

          <a-form :model="form" layout="vertical" @finish="submit" class="login-form">
            <a-form-item label="账号" name="username" :rules="[{ required: true, message: '请输入账号' }]">
              <a-input v-model:value="form.username" size="large" placeholder="请输入用户名" autocomplete="username" allow-clear>
                <template #prefix><UserOutlined class="input-icon" /></template>
              </a-input>
            </a-form-item>
            <a-form-item label="密码" name="password" :rules="[{ required: true, message: '请输入密码' }]">
              <a-input-password v-model:value="form.password" size="large" placeholder="请输入密码" autocomplete="current-password">
                <template #prefix><LockOutlined class="input-icon" /></template>
              </a-input-password>
            </a-form-item>
            <a-button type="primary" html-type="submit" size="large" block :loading="loading" class="login-submit">
              {{ loading ? '正在登录…' : '登录工作台' }}
              <ArrowRightOutlined v-if="!loading" />
            </a-button>
          </a-form>

          <div class="demo-divider"><span>演示账号 · 点击即可登录</span></div>
          <div class="demo-grid">
            <button
              v-for="account in demoAccounts"
              :key="account.username"
              type="button"
              class="demo-account"
              :disabled="loading"
              @click="quickLogin(account)"
            >
              <span class="demo-avatar" :style="{ background: account.color }">{{ account.initial }}</span>
              <span class="demo-copy">
                <span class="demo-name">{{ account.name }}<em>{{ account.role }}</em></span>
                <span class="demo-desc">{{ account.desc }}</span>
              </span>
              <ArrowRightOutlined class="demo-arrow" />
            </button>
          </div>
          <div class="demo-tip">
            演示账号统一密码 <code>Procure@123</code> · 数据仅用于项目演示
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  AccountBookOutlined,
  ApartmentOutlined,
  ArrowRightOutlined,
  AuditOutlined,
  CheckCircleFilled,
  FileTextOutlined,
  LockOutlined,
  SafetyCertificateOutlined,
  ThunderboltOutlined,
  UserOutlined,
} from '@ant-design/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { useBadgeStore } from '@/stores/badges'
import { errorMessage } from '@/api/http'

const auth = useAuthStore()
const badges = useBadgeStore()
const router = useRouter()
const route = useRoute()

const form = reactive({ username: '', password: '' })
const loading = ref(false)
const error = ref('')

const flowSteps = [
  { title: '提交采购申请', desc: '明细、预算与收款信息一次填写', icon: FileTextOutlined },
  { title: '分级审批', desc: '按部门与金额自动匹配审批链', icon: ApartmentOutlined },
  { title: '对公付款', desc: '出纳发起，外部回调异步确认', icon: AccountBookOutlined },
  { title: '回执对账', desc: '验签、幂等、重试与主动对账', icon: AuditOutlined },
]

const demoAccounts = [
  { username: 'zhangsan', name: '张三', initial: '张', role: '申请人', desc: '研发部 · 发起并跟踪采购', color: 'linear-gradient(135deg,#3156e8,#5b7cfa)' },
  { username: 'lisi', name: '李四', initial: '李', role: '部门负责人', desc: '研发部 / 市场部 · 部门审批', color: 'linear-gradient(135deg,#6d4be8,#9b6cff)' },
  { username: 'finance', name: '陈静', initial: '陈', role: '财务复核', desc: '财务部 · 复核采购申请', color: 'linear-gradient(135deg,#0d9ea3,#2ec4b6)' },
  { username: 'finance_mgr', name: '周明', initial: '周', role: '财务负责人', desc: '财务部 · 大额终审与审计', color: 'linear-gradient(135deg,#d48806,#f2b33d)' },
  { username: 'cashier', name: '赵敏', initial: '赵', role: '出纳', desc: '财务部 · 发起付款与对账', color: 'linear-gradient(135deg,#168a63,#34c38f)' },
  { username: 'admin', name: '系统管理员', initial: '管', role: '管理员', desc: '平台配置 · 审批规则维护', color: 'linear-gradient(135deg,#475569,#7c8aa1)' },
]

function fill(account: (typeof demoAccounts)[number]) {
  form.username = account.username
  form.password = 'Procure@123'
  error.value = ''
}

async function quickLogin(account: (typeof demoAccounts)[number]) {
  fill(account)
  await submit()
}

async function submit() {
  if (!form.username.trim() || !form.password) {
    error.value = '请输入用户名和密码'
    return
  }
  loading.value = true
  error.value = ''
  try {
    await auth.login(form.username.trim(), form.password)
    await badges.refresh()
    const redirect = typeof route.query.redirect === 'string' && route.query.redirect.startsWith('/') ? route.query.redirect : '/dashboard'
    await router.replace(redirect)
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 28px;
  position: relative;
  overflow: hidden;
  background:
    radial-gradient(circle at 12% 12%, rgba(76, 112, 245, 0.14), transparent 32%),
    radial-gradient(circle at 90% 86%, rgba(17, 166, 165, 0.12), transparent 30%),
    #eef2fa;
}

.login-page::before {
  content: '';
  position: absolute;
  inset: 0;
  opacity: 0.45;
  background-image: radial-gradient(#c5d0e8 1px, transparent 1px);
  background-size: 26px 26px;
  mask-image: linear-gradient(to bottom, rgba(0, 0, 0, 0.55), transparent 62%);
  pointer-events: none;
}

.login-shell {
  position: relative;
  z-index: 1;
  width: min(1240px, 100%);
  display: grid;
  grid-template-columns: minmax(0, 1.06fr) minmax(0, 0.94fr);
  background: #fff;
  border-radius: 30px;
  overflow: hidden;
  box-shadow: 0 32px 80px rgba(17, 36, 83, 0.16), 0 2px 0 rgba(255, 255, 255, 0.8) inset;
}

.brand-panel {
  position: relative;
  overflow: hidden;
  padding: 38px 42px 34px;
  display: flex;
  flex-direction: column;
  min-height: 760px;
  color: #fff;
  background:
    radial-gradient(circle at 84% 14%, rgba(84, 137, 255, 0.55), transparent 34%),
    radial-gradient(circle at 10% 86%, rgba(62, 189, 192, 0.25), transparent 34%),
    linear-gradient(150deg, #0c1b38 0%, #132953 55%, #1d2f6d 100%);
}

.brand-glow {
  position: absolute;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.08);
  pointer-events: none;
}

.brand-glow-one {
  width: 520px;
  height: 520px;
  top: -220px;
  right: -180px;
  box-shadow: 0 0 0 46px rgba(255, 255, 255, 0.025), 0 0 0 96px rgba(255, 255, 255, 0.018);
}

.brand-glow-two {
  width: 320px;
  height: 320px;
  bottom: -180px;
  left: -110px;
  box-shadow: 0 0 0 40px rgba(255, 255, 255, 0.025);
}

.brand-top {
  display: flex;
  align-items: center;
  gap: 13px;
  position: relative;
  z-index: 1;
}

.brand-mark {
  width: 46px;
  height: 46px;
  border-radius: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  background: linear-gradient(135deg, #4c7cff, #7b5cff);
  box-shadow: 0 10px 22px rgba(55, 91, 255, 0.4);
}

.brand-mark svg {
  width: 36px;
  height: 36px;
}

.brand-name {
  font-size: 21px;
  font-weight: 750;
  letter-spacing: 0.2px;
}

.brand-caption {
  font-size: 12px;
  margin-top: 2px;
  color: rgba(222, 232, 255, 0.68);
  letter-spacing: 0.4px;
}

.brand-copy {
  position: relative;
  z-index: 1;
  margin-top: 56px;
}

.brand-eyebrow {
  font-size: 11px;
  letter-spacing: 2.6px;
  color: #8fb4ff;
  font-weight: 650;
  margin-bottom: 16px;
}

.brand-copy h1 {
  margin: 0;
  font-size: clamp(32px, 3.1vw, 45px);
  line-height: 1.27;
  font-weight: 720;
  letter-spacing: -0.8px;
}

.brand-copy h1 span {
  background: linear-gradient(90deg, #93c5ff, #89e4de);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.brand-copy p {
  margin: 18px 0 0;
  max-width: 430px;
  color: rgba(219, 229, 250, 0.72);
  font-size: 14px;
  line-height: 1.85;
}

.flow-preview {
  position: relative;
  z-index: 1;
  margin-top: 38px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-width: 440px;
}

.flow-step {
  display: flex;
  align-items: center;
  gap: 13px;
  padding: 12px 15px;
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.065);
  border: 1px solid rgba(255, 255, 255, 0.09);
  backdrop-filter: blur(8px);
  transition: transform 0.2s ease, background 0.2s ease;
}

.flow-step:hover {
  transform: translateX(4px);
  background: rgba(255, 255, 255, 0.095);
}

.flow-index {
  font-size: 11px;
  font-family: 'JetBrains Mono', Consolas, monospace;
  color: rgba(160, 190, 255, 0.7);
  width: 20px;
}

.flow-icon {
  width: 34px;
  height: 34px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(114, 149, 255, 0.18);
  color: #a7c4ff;
  font-size: 16px;
}

.flow-title {
  font-size: 13.5px;
  font-weight: 600;
  color: #f3f7ff;
}

.flow-desc {
  margin-top: 2px;
  font-size: 11.5px;
  color: rgba(211, 224, 249, 0.62);
}

.flow-check {
  margin-left: auto;
  font-size: 15px;
  color: #52d0b0;
  opacity: 0.9;
}

.brand-foot {
  position: relative;
  z-index: 1;
  margin-top: auto;
  padding-top: 28px;
  display: flex;
  flex-wrap: wrap;
  gap: 8px 18px;
  font-size: 11.5px;
  color: rgba(207, 223, 250, 0.64);
}

.brand-foot span {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.brand-foot :deep(.anticon) {
  color: #7edbd3;
}

.form-panel {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 38px 48px;
  background: linear-gradient(180deg, #ffffff 0%, #fbfcff 100%);
}

.form-inner {
  width: 100%;
  max-width: 420px;
}

.welcome-tag {
  font-size: 11px;
  letter-spacing: 2.2px;
  font-weight: 700;
  color: #3156e8;
  margin-bottom: 8px;
}

.form-inner h2 {
  margin: 0;
  font-size: 28px;
  font-weight: 730;
  letter-spacing: -0.5px;
  color: #101c37;
}

.welcome-desc {
  margin: 8px 0 26px;
  color: #7a869d;
  font-size: 14px;
}

.login-error {
  margin-bottom: 16px;
  border-radius: 10px;
}

.login-form :deep(.ant-form-item) {
  margin-bottom: 17px;
}

.login-form :deep(.ant-input-affix-wrapper) {
  padding: 8px 13px;
  border-radius: 11px;
  background: #f8faff;
}

.login-form :deep(.ant-input-affix-wrapper-focused) {
  background: #fff;
}

.login-form :deep(.ant-input-prefix) {
  margin-right: 9px;
}

.input-icon {
  color: #91a0bc;
  font-size: 15px;
}

.login-submit {
  height: 46px !important;
  border-radius: 11px !important;
  font-weight: 600 !important;
  margin-top: 4px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
}

.demo-divider {
  display: flex;
  align-items: center;
  gap: 12px;
  margin: 25px 0 14px;
  font-size: 12px;
  color: #95a0b5;
  white-space: nowrap;
}

.demo-divider::before,
.demo-divider::after {
  content: '';
  flex: 1;
  height: 1px;
  background: #e9edf5;
}

.demo-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 9px;
}

.demo-account {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 9px 10px;
  border-radius: 12px;
  border: 1px solid #e7ecf6;
  background: #fff;
  cursor: pointer;
  text-align: left;
  transition: all 0.18s ease;
  min-width: 0;
}

.demo-account:hover:not(:disabled) {
  border-color: #b7c5ff;
  box-shadow: 0 6px 16px rgba(49, 86, 232, 0.11);
  transform: translateY(-1px);
}

.demo-account:disabled {
  opacity: 0.6;
  cursor: wait;
}

.demo-avatar {
  width: 32px;
  height: 32px;
  flex: 0 0 32px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 13px;
  font-weight: 650;
}

.demo-copy {
  display: flex;
  flex-direction: column;
  min-width: 0;
  line-height: 1.3;
}

.demo-name {
  font-size: 12.5px;
  font-weight: 650;
  color: #263654;
  white-space: nowrap;
  display: flex;
  align-items: center;
  gap: 5px;
}

.demo-name em {
  font-style: normal;
  font-weight: 500;
  font-size: 10px;
  color: #7b88a2;
  background: #f1f4fa;
  padding: 1px 5px;
  border-radius: 4px;
  white-space: nowrap;
}

.demo-desc {
  font-size: 10.5px;
  color: #8a95aa;
  margin-top: 2px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.demo-arrow {
  margin-left: auto;
  color: #c2cbe0;
  font-size: 10px;
  flex: 0 0 auto;
}

.demo-tip {
  margin-top: 16px;
  text-align: center;
  font-size: 11.5px;
  color: #94a0b5;
}

.demo-tip code {
  font-family: 'JetBrains Mono', Consolas, monospace;
  color: #4c5d7c;
  background: #f1f4fa;
  padding: 1px 5px;
  border-radius: 4px;
}

@media (max-width: 1020px) {
  .login-shell {
    grid-template-columns: 1fr;
    max-width: 560px;
  }
  .brand-panel {
    min-height: 0;
    padding: 30px 34px 28px;
  }
  .brand-copy {
    margin-top: 30px;
  }
  .brand-copy h1 {
    font-size: 32px;
  }
  .flow-preview {
    display: none;
  }
  .brand-foot {
    padding-top: 22px;
  }
  .form-panel {
    padding: 32px 34px 36px;
  }
}

@media (max-width: 600px) {
  .login-page {
    padding: 0;
    align-items: flex-start;
    background: #fff;
  }
  .login-shell {
    border-radius: 0;
    box-shadow: none;
    min-height: 100vh;
  }
  .brand-panel {
    padding: 24px 22px 22px;
  }
  .brand-copy {
    margin-top: 22px;
  }
  .brand-copy h1 {
    font-size: 25px;
  }
  .brand-copy p {
    display: none;
  }
  .brand-foot {
    display: none;
  }
  .form-panel {
    padding: 26px 22px 30px;
  }
  .demo-grid {
    grid-template-columns: 1fr;
  }
}
</style>
