<template>
  <el-dialog
    v-model="editor.open" class="business-dialog" append-to-body destroy-on-close
    :title="editor.editing ? '编辑 OAuth 客户端' : '新增 OAuth 客户端'" width="min(760px, calc(100vw - 32px))"
    :show-close="!editor.saving" :close-on-click-modal="false" :close-on-press-escape="!editor.saving"
    @closed="form.clientSecret = ''"
  >
    <el-alert v-if="editor.warning" :title="editor.warning" type="warning" :closable="false" show-icon />
    <el-form
      ref="formRef" :model="form" :rules="rules" :validate-on-rule-change="false" :disabled="editor.saving"
      label-position="top" class="editor-form client-form" scroll-to-error
      :scroll-into-view-options="{ block: 'center', inline: 'nearest' }"
    >
      <h3 class="form-field--wide">应用身份</h3>
      <el-form-item label="客户端 ID" prop="clientId">
        <el-input v-model.trim="form.clientId" :disabled="editor.editing" maxlength="32" placeholder="例如 admin-web" />
      </el-form-item>
      <el-form-item label="客户端类型">
        <el-radio-group v-model="form.clientType" @change="changeType">
          <el-radio-button value="PUBLIC">公开 · 浏览器</el-radio-button>
          <el-radio-button value="CONFIDENTIAL">机密 · 服务端</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item v-if="confidential" class="form-field--wide" label="客户端密钥" prop="clientSecret">
        <el-input v-model="form.clientSecret" type="password" autocomplete="new-password" show-password :placeholder="retainSecret ? '留空保留原密钥，输入新值会替换旧密钥' : '至少 16 个字符，最多 72 字节'">
          <template #append><el-button @click="generateSecret">随机生成</el-button></template>
        </el-input>
        <span class="hint">新密钥只在本次填写时可见，请先安全保存。仅交给服务器使用。</span>
      </el-form-item>
      <el-form-item label="授权方式">
        <el-select v-model="form.grant" :disabled="!confidential" @change="changeGrant">
          <el-option label="授权码 + S256 PKCE" value="authorization_code" />
          <el-option v-if="confidential" label="客户端凭证" value="client_credentials" />
        </el-select>
        <span class="hint">{{ grantHint }}</span>
      </el-form-item>
      <el-form-item label="授权范围" prop="scope">
        <el-input v-model="form.scope" maxlength="256" placeholder="例如 server,openid,profile" />
        <span class="hint">多个范围用英文逗号分隔。{{ interactive ? '使用 profile 需同时申请 openid。' : '服务身份不能申请 openid 或 profile。' }}</span>
      </el-form-item>
      <template v-if="interactive">
        <el-form-item class="form-field--wide" label="回调地址" prop="redirects">
          <el-input v-model="form.redirects" type="textarea" :rows="2" placeholder="https://app.example.com/oauth/callback" />
          <span class="hint">每行一条，必须与请求中的地址完全一致。仅本机调试允许 HTTP，不能包含通配符或 # 片段。</span>
        </el-form-item>
        <el-form-item label="登录渠道" prop="allowedLoginTypes">
          <el-checkbox-group v-model="form.allowedLoginTypes">
            <el-checkbox value="ADMIN_PWD">管理台账号密码</el-checkbox>
          </el-checkbox-group>
        </el-form-item>
        <el-form-item label="授权确认">
          <el-switch v-model="form.autoapprove" active-text="自动授权" />
          <span class="hint">{{ form.autoapprove ? '仅适用于可信的自有应用，用户将跳过确认。' : '第三方应用应保留用户确认步骤。' }}</span>
        </el-form-item>
      </template>

      <h3 class="form-field--wide">令牌有效期</h3>
      <el-form-item label="访问令牌（秒）" prop="accessTokenValidity">
        <el-input-number v-model="form.accessTokenValidity" :min="1" :max="2147483647" :precision="0" controls-position="right" />
      </el-form-item>
      <el-form-item v-if="confidential && interactive" label="刷新令牌">
        <el-switch v-model="form.refresh" active-text="允许刷新访问令牌" />
      </el-form-item>
      <el-form-item v-if="confidential && interactive && form.refresh" label="刷新令牌（秒）" prop="refreshTokenValidity">
        <el-input-number v-model="form.refreshTokenValidity" :min="1" :max="2147483647" :precision="0" controls-position="right" />
      </el-form-item>

      <template v-if="interactive">
        <h3 class="form-field--wide">登录会话</h3>
        <el-form-item label="单点登录（SSO）">
          <el-switch v-model="form.ssoEnabled" active-text="复用已有登录状态" />
          <span class="hint">控制浏览器是否免于再次输入账号密码。</span>
        </el-form-item>
        <el-form-item label="用户信息">
          <el-switch v-model="form.returnUserInfo" active-text="令牌响应附带用户信息" />
          <span class="hint">仅在请求 server 范围时生效，第三方应用建议关闭。</span>
        </el-form-item>
        <el-form-item label="同时登录策略">
          <el-select v-model="form.loginPolicy">
            <el-option v-for="item in loginPolicies" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
          <span class="hint">{{ loginPolicies.find(item => item.value === form.loginPolicy)?.hint }}</span>
        </el-form-item>
        <el-form-item v-if="form.loginPolicy === 'LIMITED'" label="本客户端最大会话数" prop="maxSessions">
          <el-input-number v-model="form.maxSessions" :min="1" :max="100" :precision="0" controls-position="right" />
        </el-form-item>
        <el-form-item class="first-column" label="空闲超时（秒）" prop="idleTimeout">
          <el-input-number v-model="form.idleTimeout" :min="60" :max="86400" :precision="0" controls-position="right" />
          <span class="hint">60 至 86400 秒，默认 30 分钟。</span>
        </el-form-item>
        <el-form-item label="最长登录时间（秒）" prop="maxSessionTime">
          <el-input-number v-model="form.maxSessionTime" :min="60" :max="2592000" :precision="0" controls-position="right" />
          <span class="hint">不得短于空闲超时，最长 30 天。</span>
        </el-form-item>
      </template>
    </el-form>
    <template #footer>
      <el-button :disabled="editor.saving" @click="editor.open = false">取消</el-button>
      <el-button :disabled="!canSave" type="primary" v-stable-loading="editor.saving" :loading="editor.saving" @click="save">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as api from './api'
import { clientForm, clientPayload, loginPolicies, redirectList, validRedirect } from './policy'

const props = defineProps({
  canCreate: { type: Boolean, required: true },
  canEdit: { type: Boolean, required: true }
})
const emit = defineEmits(['saved'])

const editor = reactive({ open: false, editing: false, saving: false, originalType: '', warning: '' })
const form = ref(clientForm())
const formRef = ref()
const confidential = computed(() => form.value.clientType === 'CONFIDENTIAL')
const interactive = computed(() => form.value.grant === 'authorization_code')
const retainSecret = computed(() => editor.editing && editor.originalType === 'CONFIDENTIAL')
const canSave = computed(() => editor.editing ? props.canEdit : props.canCreate)
const grantHint = computed(() => {
  if (!confidential.value) return '浏览器无法保管密钥，仅允许授权码，不签发刷新令牌。'
  return interactive.value ? '用户登录后由服务器用密钥和 PKCE 换取令牌。' : '服务之间调用，不登录用户，不签发刷新令牌。'
})

function validate(check) {
  return { trigger: 'blur', validator: (_rule, value, done) => {
    const message = check(value)
    done(message ? new Error(message) : undefined)
  } }
}

const requiredNumber = { type: 'number', required: true, message: '请填写有效整数', trigger: 'blur' }
const rules = {
  clientId: [validate(value => {
    if (!/^[A-Za-z0-9][A-Za-z0-9._-]{0,31}$/.test(value)) return '以字母或数字开头，可含点、横线和下划线'
    if (/^(cache|page)$/i.test(value)) return '请更换客户端 ID，此标识已保留'
  })],
  clientSecret: [validate(value => {
    if (!value && retainSecret.value) return
    if (value.length < 16 || new TextEncoder().encode(value).length > 72 || value.trim() !== value) {
      return '至少 16 个字符，不超过 72 字节，首尾不能有空格'
    }
  })],
  scope: [validate(value => {
    const scopes = value.split(',').map(scope => scope.trim())
    if (scopes.some(scope => !/^[A-Za-z0-9._:-]+$/.test(scope))) return '请输入有效授权范围，避免空项或非法字符'
    if (new Set(scopes).size !== scopes.length) return '授权范围不能重复'
    if (!interactive.value && scopes.some(scope => ['openid', 'profile'].includes(scope))) return '服务凭证仅支持非用户范围'
    if (scopes.includes('profile') && !scopes.includes('openid')) return '使用 profile 需同时申请 openid'
    if (interactive.value && form.value.returnUserInfo && !scopes.includes('server')) return '返回用户信息需同时允许 server'
  })],
  redirects: [validate(value => {
    const urls = redirectList(value)
    if (!urls.length || !urls.every(validRedirect)) return '请逐行输入完整 HTTPS 地址，或本机 HTTP 地址'
    if (urls.join(',').length > 256) return '全部地址和分隔符总长不能超过 256 个字符'
    if (new Set(urls).size !== urls.length) return '回调地址不能重复'
  })],
  allowedLoginTypes: [{ type: 'array', required: true, min: 1, message: '请至少选择一个登录渠道', trigger: 'change' }],
  accessTokenValidity: [requiredNumber],
  refreshTokenValidity: [requiredNumber],
  maxSessions: [requiredNumber],
  idleTimeout: [requiredNumber],
  maxSessionTime: [requiredNumber, validate(value => value < form.value.idleTimeout ? '最长登录时间不能短于空闲超时' : '')]
}

function generateSecret() {
  const bytes = crypto.getRandomValues(new Uint8Array(24))
  form.value.clientSecret = Array.from(bytes, byte => byte.toString(16).padStart(2, '0')).join('')
  formRef.value?.clearValidate('clientSecret')
}

function changeType() {
  if (!confidential.value) {
    form.value.clientSecret = ''
    form.value.grant = 'authorization_code'
    form.value.refresh = false
  }
  formRef.value?.clearValidate()
}

function changeGrant() {
  if (!interactive.value) form.value.refresh = false
  formRef.value?.clearValidate()
}

function openCreate() {
  if (!props.canCreate || editor.saving) return
  form.value = clientForm()
  Object.assign(editor, { editing: false, originalType: '', warning: '', open: true })
}

function openEdit(row) {
  if (!props.canEdit || editor.saving) return
  form.value = clientForm(row)
  editor.editing = true
  editor.originalType = form.value.clientType
  editor.warning = row.authorizedGrantTypes?.split(',').includes('plat')
    ? '此客户端仍使用旧版 plat。保存前请确认新的授权方式、客户端类型和回调地址。'
    : row.configurationError || ''
  editor.open = true
}

async function save() {
  if (!canSave.value || editor.saving) return
  editor.saving = true
  try {
    if (!(await formRef.value.validate().catch(() => false))) return
    if (retainSecret.value && (!confidential.value || form.value.clientSecret)) {
      await ElMessageBox.confirm('原密钥将在保存后失效，请确认已同步调整接入应用。', '确认更换凭据', { type: 'warning' })
    }
    const payload = clientPayload(form.value)
    const result = await (editor.editing ? api.update(payload) : api.create(payload))
    if (result === false) { ElMessage.error('保存未完成'); return }
    ElMessage.success('客户端配置已保存')
    editor.open = false
    emit('saved')
  } catch {
    // 取消更换凭据或请求失败时保留填写内容，接口错误由请求层提示。
  } finally { editor.saving = false }
}

defineExpose({ openCreate, openEdit })
</script>

<style scoped>
.client-form h3 { margin: 4px 0 16px; color: #242424; font-size: 15px; font-weight: 600; }
.client-form h3:not(:first-child) { border-top: 1px solid #eee; padding-top: 18px; }
.hint { display: block; flex-basis: 100%; margin-top: 6px; color: #737373; font-size: 12px; line-height: 1.55; }
.first-column { grid-column: 1; }
.el-alert { margin-bottom: 16px; }
.el-input-number { width: 100%; }
.client-form :deep(.el-textarea__inner) { min-height: 76px; }
.client-form :deep(.el-form-item__error) { position: static; line-height: 1.5; }
@media (max-width: 640px) {
  .client-form { grid-template-columns: minmax(0, 1fr); }
}
</style>
