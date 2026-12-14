<template>
  <div class="resource-page">
    <header class="page-heading">
      <div class="page-heading__copy"><div class="page-eyebrow">PORIA / 组织与权限</div><h1>菜单管理</h1><p>定义导航结构。path 同时决定页面路由与前端目录。</p></div>
    </header>
    <div class="resource-toolbar">
      <div class="filter-bar">
        <el-input :disabled="!canRead" v-model="query.name" placeholder="搜索菜单名称" clearable @keyup.enter="search" />
        <el-input :disabled="!canRead" v-model="query.platform" placeholder="搜索平台" clearable @keyup.enter="search" />
        <el-button :disabled="!canRead" type="primary" plain @click="search">查询</el-button>
        <el-button :disabled="!canRead" @click="resetSearch">重置</el-button>
      </div>
      <div class="page-heading__actions">

        <el-button :disabled="!canRead" @click="load">刷新</el-button>
        <el-button :disabled="!canCreate || !typeChoices.length" type="primary" @click="openCreate()">新增菜单</el-button>
      </div>
    </div>
    <section class="surface-card">
      <div v-if="typeError" class="resource-error" role="alert"><span>菜单类型加载失败：{{ typeError }}</span><el-button link type="primary" @click="loadTypes">重试</el-button></div>
      <div v-if="accessError" class="resource-error" role="alert"><span>{{ accessError }}</span><el-button link type="primary" @click="load">重试</el-button></div>
      <div v-if="!canRead && canCreate" class="resource-error" role="status">未授予菜单树查询权限，只能新增顶级菜单。</div>
      <div v-if="loadError" class="resource-error" role="alert"><span>{{ loadError }}</span><el-button :disabled="!canRead" link type="primary" @click="load">重试</el-button></div>

      <el-table v-loading="loading" :data="visibleRows" row-key="id" class="data-table" empty-text="暂无数据" style="width:100%">
        <el-table-column prop="name" label="名称" :min-width="190" show-overflow-tooltip>
          <template #default="scope"><div class="tree-label" :style="{ paddingLeft: `${scope.row.__depth * 18}px` }"><button v-if="scope.row.__hasChildren" class="tree-label__toggle" type="button" :aria-expanded="expandedIds.has(scope.row.id)" @click="toggleNode(scope.row)"><span :class="{ 'tree-label__arrow--open': expandedIds.has(scope.row.id) }">›</span>{{ displayResourceValue(scope.row.name, {}, [], scope.row) }}</button><span v-else class="tree-label__leaf"><span class="tree-label__spacer" />{{ displayResourceValue(scope.row.name, {}, [], scope.row) }}</span></div></template>
        </el-table-column>
        <el-table-column prop="icon" label="图标" :min-width="125" show-overflow-tooltip>
          <template #default="scope"><span class="menu-icon-cell"><MenuIcon :name="scope.row.icon" /><span>{{ scope.row.icon || '默认' }}</span></span></template>
        </el-table-column>
        <el-table-column prop="path" label="路由 path" :min-width="220" show-overflow-tooltip>
          <template #default="scope">{{ displayResourceValue(scope.row.path, {}, [], scope.row) }}</template>
        </el-table-column>
        <el-table-column prop="permission" label="权限标识" :min-width="180" show-overflow-tooltip>
          <template #default="scope">{{ displayResourceValue(scope.row.permission, {}, [], scope.row) }}</template>
        </el-table-column>
        <el-table-column prop="type" label="类型" :min-width="130" show-overflow-tooltip>
          <template #default="scope">{{ displayResourceValue(scope.row.type, {}, typeChoices, scope.row) }}</template>
        </el-table-column>
        <el-table-column prop="platform" label="平台" :min-width="130" show-overflow-tooltip>
          <template #default="scope">{{ displayResourceValue(scope.row.platform, {}, [], scope.row) }}</template>
        </el-table-column>
        <el-table-column prop="sort" label="排序" :min-width="130" show-overflow-tooltip>
          <template #default="scope">{{ displayResourceValue(scope.row.sort, {}, [], scope.row) }}</template>
        </el-table-column>
        <el-table-column label="操作" min-width="190" fixed="right">
          <template #default="scope">

            <el-button :disabled="!canEdit || !typeChoices.length" link type="primary" @click="openEdit(scope.row)">编辑</el-button>
            <el-button :disabled="!canRemove || scope.row.__hasChildren" :title="scope.row.__hasChildren ? '请先处理下级菜单或按钮' : ''" link type="danger" @click="remove(scope.row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

    </section>
    <EditDialog ref="editorRef" :can-create="canCreate" :can-edit="canEdit" :type-choices="typeChoices" :tree="tree" @saved="afterMenuSaved" />
  </div>
</template>

<script setup>
import EditDialog from './EditDialog.vue'
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { displayResourceValue } from '@/core/resourceValues'
import MenuIcon from '@/ui/MenuIcon.vue'
import { useSession } from '@/core/session'
import { clearMenuRoutes, installMenuRoutes } from '@/core/router'
import { useEnumOptions } from '@/core/enumOptions'
import * as api from './api'
import { useRequestController } from '@/core/requestController'
import { useListRouteState } from '@/core/listRouteState'
import { useResourcePermissions } from '@/core/permissions'

const nextListRequest = useRequestController()

const permissions = useResourcePermissions('menu')
const canRead = permissions.canRead
const administrator = ref(false)
const accessError = ref('')
const canWrite = computed(() => administrator.value && !loading.value && !loadError.value)
const canCreate = computed(() => canWrite.value && permissions.canCreate.value)
const canEdit = computed(() => canWrite.value && permissions.canEdit.value)
const canRemove = computed(() => canWrite.value && permissions.canRemove.value)

const session = useSession()

const { options: typeChoices, error: typeError, load: loadTypes } = useEnumOptions(
  api.typeOptions, () => canRead.value || permissions.canCreate.value || permissions.canEdit.value
)

async function loadAdministrator(request) {
  administrator.value = false
  accessError.value = ''
  if (!permissions.canCreate.value && !permissions.canEdit.value && !permissions.canRemove.value) return
  try {
    const allowed = await api.administrator(request)
    if (!request.signal.aborted) administrator.value = allowed === true
  } catch {
    if (!request.signal.aborted) accessError.value = '管理员身份核验失败，暂时无法修改菜单。'
  }
}

async function refreshMenus() {
  try {
    const menus = await session.ensureMenus({ force: true })
    clearMenuRoutes()
    installMenuRoutes(menus)
  } catch {
    ElMessage.warning('菜单已更新，当前导航刷新失败，请重新加载页面。')
  }
}

const loading = ref(false)
const loadError = ref('')
const tree = ref([])
const rows = ref([])
let loadSequence = 0

const query = reactive({ name: '', platform: '' })

const { syncListRoute } = useListRouteState({ query, reload: load, isLoading: () => loading.value })

const expandedIds = ref(new Set())
const visibleRows = computed(() => {
  const result = []
  function append(nodes, depth) {
    for (const node of nodes) {
      const { children, ...row } = node
      const hasChildren = Boolean(children?.length)
      result.push({ ...row, __depth: depth, __hasChildren: hasChildren })
      if (hasChildren && expandedIds.value.has(node.id)) append(children, depth + 1)
    }
  }
  append(rows.value, 0)
  return result
})
function toggleNode(row) {
  const next = new Set(expandedIds.value)
  if (next.has(row.id)) next.delete(row.id)
  else next.add(row.id)
  expandedIds.value = next
}
function expandAll() {
  const ids = new Set()
  function append(nodes) {
    for (const node of nodes) if (node.children?.length) { ids.add(node.id); append(node.children) }
  }
  append(rows.value)
  expandedIds.value = ids
}

async function load() {
  const sequence = ++loadSequence
  const request = nextListRequest()
  void loadAdministrator(request)
  if (!canRead.value) {
    tree.value = []
    rows.value = []
    loading.value = false
    loadError.value = ''
    return
  }
  loading.value = true
  try {
    const params = await syncListRoute()
    if (!params || sequence !== loadSequence) return
    const data = await api.list({}, request)
    if (sequence !== loadSequence) return
    if (!Array.isArray(data)) throw new Error('菜单树格式错误，请重试')
    tree.value = data
    rows.value = api.filterMenus(tree.value, params)

    if (Object.values(query).some(value => value !== '')) expandAll()
    loadError.value = ''
  } catch (error) {
    if (sequence === loadSequence && error?.code !== 'ERR_CANCELED') loadError.value = (error?.message || '数据加载失败')
  } finally {
    if (sequence === loadSequence) loading.value = false
  }
}

function search() { return load() }
function resetSearch() { query.name = ''; query.platform = ''; return search() }

async function remove(row) {
  if (!canRemove.value || row.__hasChildren) return
  try { await ElMessageBox.confirm(`确认删除“${row.name}”及其角色授权吗？`, '确认删除', { type: 'warning' }) } catch { return }
  try {
    const result = await api.remove(row.id)
    if (result === false) { ElMessage.error('删除未完成'); return }
    ElMessage.success('删除成功')

    await load()
    await refreshMenus()
  } catch { /* 请求层显示错误。 */ }
}

onMounted(load)

const editorRef = ref()
function openCreate(defaults = {}) {
  if (canCreate.value) editorRef.value?.openCreate(defaults)
}
function openEdit(row) {
  if (canEdit.value) return editorRef.value?.openEdit(row)
}

async function afterMenuSaved() { await load(); await refreshMenus() }
</script>

<style scoped>.path-hint { grid-column: 1 / -1; padding: 14px; border-radius: 4px; background: #f6f6f6; color: #595959; font-size: 12px; line-height: 1.6; }.path-hint p { margin: 6px 0; }.path-hint code { color: #565656; font-weight: 700; }.menu-icon-cell { display: inline-flex; align-items: center; gap: 7px; color: #737373; }.menu-icon-cell .el-icon { color: #8d8d8d; font-size: 16px; }</style>
