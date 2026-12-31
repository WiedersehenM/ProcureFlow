<template>
  <a-config-provider :locale="zhCN" :theme="theme">
    <router-view />
  </a-config-provider>
</template>

<script setup lang="ts">
import zhCN from 'ant-design-vue/es/locale/zh_CN'

const theme = {
  token: {
    colorPrimary: '#3156e8',
    colorInfo: '#3156e8',
    colorSuccess: '#159a6b',
    colorWarning: '#e8941a',
    colorError: '#d84a4a',
    colorText: '#15213b',
    colorTextSecondary: '#66738d',
    colorBorder: '#dfe5f0',
    colorBgLayout: '#f3f5fb',
    borderRadius: 8,
    borderRadiusLG: 14,
    controlHeight: 38,
    fontFamily: "'Inter', 'PingFang SC', 'Microsoft YaHei', 'Segoe UI', system-ui, sans-serif",
    fontSize: 14,
  },
  components: {
    Button: { fontWeight: 500, primaryShadow: '0 6px 14px rgba(49, 86, 232, 0.22)' },
    Card: { borderRadiusLG: 16 },
    Table: {
      headerBg: '#f7f8fc',
      headerColor: '#6a7690',
      headerSplitColor: 'transparent',
      rowHoverBg: '#f7f9ff',
      borderColor: '#edf0f6',
      cellPaddingBlock: 13,
    },
    Input: { activeShadow: '0 0 0 3px rgba(49, 86, 232, 0.10)' },
    Select: { optionSelectedBg: '#eef2ff' },
    Modal: { borderRadiusLG: 16 },
    Drawer: { colorBgElevated: '#ffffff' },
    Tabs: { itemSelectedColor: '#3156e8', inkBarColor: '#3156e8' },
    Pagination: { itemActiveBg: '#eef2ff' },
  },
}
</script>
