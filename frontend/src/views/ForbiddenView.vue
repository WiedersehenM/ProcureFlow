<template>
  <div class="forbidden-wrap">
    <div class="pf-card forbidden-card">
      <div class="lock-orbit">
        <div class="lock-icon"><SafetyCertificateOutlined /></div>
      </div>
      <div class="forbidden-code">403 · ACCESS DENIED</div>
      <h1>当前账号无权访问此页面</h1>
      <p>你的角色（{{ auth.primaryRoleLabel }}）没有该功能所需权限。如需使用，请联系系统管理员调整角色配置。</p>
      <div class="forbidden-actions">
        <a-button type="primary" size="large" @click="router.replace({ name: 'dashboard' })">返回工作台</a-button>
        <a-button size="large" @click="router.back()">返回上一页</a-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import { SafetyCertificateOutlined } from '@ant-design/icons-vue'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()
</script>

<style scoped>
.forbidden-wrap {
  min-height: calc(100vh - 180px);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px 0 50px;
}

.forbidden-card {
  width: min(540px, 100%);
  padding: 46px 40px 40px;
  text-align: center;
  background:
    radial-gradient(circle at 50% 0%, rgba(76, 112, 245, 0.1), transparent 42%),
    #fff;
}

.lock-orbit {
  width: 92px;
  height: 92px;
  margin: 0 auto 22px;
  border-radius: 28px;
  background: linear-gradient(135deg, #edf2ff, #f1edff);
  display: flex;
  align-items: center;
  justify-content: center;
  transform: rotate(-4deg);
  box-shadow: 0 14px 28px rgba(60, 85, 200, 0.13);
}

.lock-icon {
  font-size: 40px;
  color: #4c67dd;
  transform: rotate(4deg);
}

.forbidden-code {
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 2px;
  color: #7f93e0;
}

.forbidden-card h1 {
  margin: 10px 0 0;
  font-size: 24px;
  font-weight: 720;
  letter-spacing: -0.4px;
  color: #15243f;
}

.forbidden-card p {
  margin: 12px auto 0;
  max-width: 410px;
  font-size: 13.5px;
  line-height: 1.8;
  color: #7d89a0;
}

.forbidden-actions {
  display: flex;
  justify-content: center;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 26px;
}
</style>
