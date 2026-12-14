<template>
  <el-dialog class="business-dialog" :close-on-click-modal="!editor.saving" :close-on-press-escape="!editor.saving" v-model="editor.open" :title="editor.editing ? '编辑菜单' : '新增菜单'" width="min(680px, calc(100vw - 32px))" append-to-body>
    <el-form ref="formRef" :model="editor.form" :rules="formRules" :validate-on-rule-change="false" scroll-to-error :scroll-into-view-options="{ block: 'center', inline: 'nearest' }" label-position="top" class="editor-form">
      <el-form-item label="菜单名称" prop="name">
        <el-input v-model="editor.form.name" placeholder="请输入菜单名称" @update:model-value="clearFieldError('name')" />
      </el-form-item>
      <el-form-item label="菜单类型" prop="type">
        <el-select v-model="editor.form.type" style="width:100%" placeholder="请选择菜单类型" @change="changeType"><el-option v-for="option in typeChoices" :key="option.value" :label="option.label" :value="option.value" /></el-select>
      </el-form-item>
      <el-form-item label="所属平台" prop="platform">
        <el-input v-model="editor.form.platform" :placeholder="platformHint" clearable @change="changePlatform" />
        <span class="field-hint">{{ platformHint }}</span>
      </el-form-item>
      <el-form-item label="上级菜单" prop="parentId">
        <el-tree-select v-model="editor.form.parentId" :data="parents" :props="{ label: 'name', children: 'children' }" node-key="id" popper-class="department-tree-popper" :indent="22" highlight-current check-strictly filterable default-expand-all style="width:100%" placeholder="请选择上级菜单" @change="clearFieldError('parentId')" />
      </el-form-item>
      <el-form-item v-if="!button" label="菜单用途" prop="directory">
        <el-radio-group v-model="editor.form.directory" @change="clearFieldError('path')">
          <el-radio :value="false">页面</el-radio>
          <el-radio :value="true">目录</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item v-if="!button" label="路由 path" prop="path">
        <el-input v-model="editor.form.path" :placeholder="editor.form.directory ? '目录路径可留空' : '例如 /admin/menu/index'" @update:model-value="clearFieldError('path')" />
      </el-form-item>
      <el-form-item label="权限标识" prop="permission">
        <el-input v-model="editor.form.permission" :placeholder="button ? '请输入按钮权限标识' : '选填'" @update:model-value="clearFieldError('permission')" />
      </el-form-item>
      <el-form-item label="图标" prop="icon">
        <IconPicker v-model="editor.form.icon" />
      </el-form-item>
      <el-form-item label="排序" prop="sort">
        <el-input-number v-model="editor.form.sort" :min="0" controls-position="right" style="width:100%" @update:model-value="clearFieldError('sort')" />
      </el-form-item>
      <div class="path-hint" aria-live="polite">
        <span v-if="button">按钮仅用于操作授权，不生成页面路由。</span>
        <span v-else-if="editor.form.directory">目录用于归类下级菜单，路径可作为下级相对路径的前缀。</span>
        <span v-else>相对路径会拼接上级路径。站内页面需有对应的 index.vue 和 api.js。</span>
        <p v-if="!button && preview.path">完整路径 <code>{{ preview.path }}</code></p>
        <p v-if="preview.error && editor.form[preview.field]" class="path-warning">{{ preview.error }}</p>
        <p v-if="preview.warning" class="path-warning">{{ preview.warning }}</p>
        <p v-if="!editor.editing">新增后需在角色管理中分配菜单权限。</p>
      </div>
    </el-form>
    <template #footer><el-button :disabled="editor.saving" @click="editor.open = false">取消</el-button><el-button :disabled="!(editor.editing ? canEdit : canCreate)" type="primary" v-stable-loading="editor.saving" :loading="editor.saving" @click="save">保存</el-button></template>
  </el-dialog>
</template>

<script setup>
import { computed, nextTick, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { isButtonMenu } from '@/core/menu'
import { normalizeSelectValue } from '@/core/resourceValues'

import * as api from './api'
import { inspectMenu, isDirectory, parentOptions } from './validation'
import IconPicker from '@/ui/IconPicker.vue'

const props = defineProps({
  canCreate: { type: Boolean, required: true },
  canEdit: { type: Boolean, required: true },
  tree: { type: Array, required: true },
  typeChoices: { type: Array, required: true }
})
const emit = defineEmits(["saved"])

const defaultMenuType = computed(() => props.typeChoices.find(option => option.key === 'left')?.value)
const prepareEdit = row => ({
  menuId: row.id, name: row.name ?? '', path: row.path ?? '', permission: row.permission ?? '',
  parentId: row.parentId ?? -1, icon: row.icon ?? '', type: row.type ?? defaultMenuType.value,
  platform: row.platform ?? '', sort: row.sort ?? 0, directory: isDirectory(props.tree, row)
})

const editor = reactive({ open: false, editing: false, saving: false, originalPlatform: '', form: {} })

const formRef = ref()
const button = computed(() => isButtonMenu(editor.form, props.typeChoices))
const platformHint = computed(() => editor.originalPlatform ? `选填，留空保留原平台 ${editor.originalPlatform}` : '选填，留空使用 admin')
const parents = computed(() => {
  const options = parentOptions(props.tree, editor.form, editor.originalPlatform)
  return button.value ? options.map(root => ({ ...root, disabled: true })) : options
})
const preview = computed(() => inspectMenu(props.tree, editor.form, editor.originalPlatform, props.typeChoices))
const formRules = computed(() => ({
  name: [{ required: true, whitespace: true, message: '请填写菜单名称', trigger: 'submit' }],
  type: [{ required: true, message: '请选择菜单类型', trigger: 'submit' }],
  parentId: [{ required: true, message: '请选择上级菜单', trigger: 'submit' }],
  path: button.value || editor.form.directory ? [] : [{ required: true, whitespace: true, message: '请填写页面路径', trigger: 'submit' }],
  permission: button.value ? [{ required: true, whitespace: true, message: '请填写按钮权限标识', trigger: 'submit' }] : []
}))

function showEditor(form, editing) {
  form.type = normalizeSelectValue(form.type, {  }, props.typeChoices)
  editor.editing = editing
  editor.originalPlatform = editing ? form.platform : ''
  editor.form = form
  editor.open = true
  nextTick(() => formRef.value?.clearValidate())
}

function clearFieldError(field) { formRef.value?.clearValidate(field) }

function changeType() {
  if (button.value && String(editor.form.parentId) === '-1') editor.form.parentId = null
  clearFieldError(['type', 'path', 'parentId', 'permission'])
}

function changePlatform() {
  function includesParent(nodes) {
    return nodes.some(node => String(node.id) === String(editor.form.parentId) || includesParent(node.children || []))
  }
  if (!includesParent(parents.value)) editor.form.parentId = null
  clearFieldError('parentId')
}

function openCreate(defaults = {}) {
  if (!props.canCreate) return
  showEditor({ name: '', path: '', permission: '', parentId: -1, icon: '', type: defaultMenuType.value, platform: '', sort: 0, directory: false, ...defaults }, false)
}

async function openEdit(row) {
  if (!props.canEdit) return
  try { showEditor(await prepareEdit(row), true) }
  catch (error) { if (!error?.response && !error?.config) ElMessage.error(error?.message || '编辑信息加载失败') }
}

async function save() {
  if (editor.saving || !(editor.editing ? props.canEdit : props.canCreate)) return
  editor.saving = true
  try {
    if (!(await formRef.value.validate().catch(() => false))) return
    const form = { ...editor.form }
    if (button.value) { form.path = ''; form.directory = false }
    const { error, field } = inspectMenu(props.tree, form, editor.originalPlatform, props.typeChoices)
    if (error) {
      ElMessage.warning(error)
      if (field) formRef.value.scrollToField(field)
      return
    }
    const result = await (editor.editing ? api.update(form) : api.create(form))
    if (result === false) { ElMessage.error('保存未完成'); return }
    ElMessage.success(editor.editing ? '保存成功' : '新增成功，请在角色管理中分配菜单权限')
    editor.open = false
    emit('saved')

  } catch {
    // 请求层显示错误，保留填写内容。
  } finally { editor.saving = false }
}

defineExpose({ openCreate, openEdit })

</script>

<style scoped>
.field-hint { margin-top: 6px; color: var(--muted); font-size: 12px; line-height: 1.5; }
.path-hint { grid-column: 1 / -1; padding: 14px; border-radius: 4px; background: #f6f6f6; color: #595959; font-size: 12px; line-height: 1.6; overflow-wrap: anywhere; }
.path-hint p { margin: 6px 0 0; }
.path-hint code { color: #565656; font-weight: 700; }
.path-warning { color: #a94637; }
</style>
