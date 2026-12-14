<template>
  <div class="resource-page">
    <header class="page-heading">
      <div class="page-heading__copy"><div class="page-eyebrow">PORIA / 组织与权限</div><h1>角色管理</h1><p>分配功能菜单，并设置角色可访问的部门数据范围。</p></div>
    </header>
    <div class="resource-toolbar">
      <div class="filter-bar">
        <el-input :disabled="!canRead" v-model="query.roleName" placeholder="搜索角色名称" clearable @keyup.enter="search" />
        <el-input :disabled="!canRead" v-model="query.roleCode" placeholder="搜索角色编码" clearable @keyup.enter="search" />
        <el-button :disabled="!canRead" type="primary" plain @click="search">查询</el-button>
        <el-button :disabled="!canRead" @click="resetSearch">重置</el-button>
      </div>
      <div class="page-heading__actions">

        <el-button :disabled="!canRead" @click="load">刷新</el-button>
        <el-button :disabled="!canCreate || !dataScopeOptions.length" type="primary" @click="openCreate()">新增角色</el-button>
      </div>
    </div>
    <section class="surface-card">
      <div v-if="scopeError" class="resource-error" role="alert"><span>数据权限选项加载失败：{{ scopeError }}</span><el-button link type="primary" @click="loadScopes">重试</el-button></div>
      <div v-if="loadError" class="resource-error" role="alert"><span>{{ loadError }}</span><el-button :disabled="!canRead" link type="primary" @click="load">重试</el-button></div>

      <el-table v-loading="loading" :data="rows" row-key="roleId" class="data-table" empty-text="暂无数据" style="width:100%">
        <el-table-column prop="roleName" label="角色名称" :min-width="130" show-overflow-tooltip>
          <template #default="scope">{{ displayResourceValue(scope.row.roleName, {}, [], scope.row) }}</template>
        </el-table-column>
        <el-table-column prop="roleCode" label="角色编码" :min-width="130" show-overflow-tooltip>
          <template #default="scope">{{ displayResourceValue(scope.row.roleCode, {}, [], scope.row) }}</template>
        </el-table-column>
        <el-table-column prop="roleDesc" label="描述" :min-width="220" show-overflow-tooltip>
          <template #default="scope">{{ displayResourceValue(scope.row.roleDesc, {}, [], scope.row) }}</template>
        </el-table-column>
        <el-table-column prop="dsType" label="数据权限" :min-width="130" show-overflow-tooltip>
          <template #default="scope"><span :class="{ 'scope-error': dataScopeOptions.length && !scopeOption(scope.row.dsType) }">{{ scopeOption(scope.row.dsType)?.label || (dataScopeOptions.length ? `未支持（${scope.row.dsType}）` : scope.row.dsType) }}</span></template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" :min-width="180" show-overflow-tooltip>
          <template #default="scope">{{ displayResourceValue(scope.row.createTime, {}, [], scope.row) }}</template>
        </el-table-column>
        <el-table-column label="操作" min-width="190" fixed="right">
          <template #default="scope">
            <el-button :disabled="!canMenus" link type="primary" @click="openMenus(scope.row)">菜单权限</el-button>
            <el-button :disabled="!canEdit || !dataScopeOptions.length" link type="primary" @click="openEdit(scope.row)">编辑</el-button>
            <el-button :disabled="!canRemove || api.isAdminRoleCode(scope.row.roleCode)" link type="danger" @click="remove(scope.row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="total > 0" class="table-footer">
        <span>共 {{ total }} 条记录</span>
        <el-pagination :current-page="page.current" :page-size="page.size" :disabled="!canRead || (loading)" :page-sizes="[10, 20, 50]" :total="total" layout="sizes, prev, pager, next" @update:page-size="changePageSize" @update:current-page="changePage" />
      </div>
    </section>
    <EditDialog ref="editorRef" :data-scope-options="dataScopeOptions" :scope-option="scopeOption" :departments="departments" :department-error="departmentError" :scope-ids="scopeIds" :load-departments="loadDepartments" :can-create="canCreate" :can-edit="canEdit" @saved="load" />
  </div>
  <MenuPermissionDialog ref="permissionRef" :can-menus="canMenus" />
</template>

<script setup>
import MenuPermissionDialog from './MenuPermissionDialog.vue'
import EditDialog from './EditDialog.vue'
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { displayResourceValue } from '@/core/resourceValues'
import { useEnumOptions } from '@/core/enumOptions'
import * as api from './api'
import { useRequestController } from '@/core/requestController'
import { useListRouteState } from '@/core/listRouteState'
import { useResourcePermissions } from '@/core/permissions'
import { useSession } from '@/core/session'

const nextListRequest = useRequestController()

const session = useSession()
const permissions = useResourcePermissions('role')
const adminRoleIds = ref([])
const administrator = computed(() => adminRoleIds.value.some(id => session.permissions.includes(`ROLE_${id}`)))
const canRead = permissions.canRead
const canCreate = computed(() => administrator.value && permissions.canCreate.value)
const canEdit = computed(() => administrator.value && permissions.canEdit.value)
const canRemove = computed(() => administrator.value && permissions.canRemove.value)
const canMenus = computed(() => administrator.value && permissions.canMenus.value)

const { options: dataScopeOptions, error: scopeError, load: loadScopes } = useEnumOptions(
  api.dataScopeOptions, () => canRead.value || canCreate.value || canEdit.value
)

function scopeOption(value) { return dataScopeOptions.value.find(option => String(option.value) === String(value)) }

const departments = ref([])

const departmentError = ref('')

let departmentsLoading = false

function scopeIds(value) { return String(value || '').split(',').map(id => id.trim()).filter(Boolean) }

async function loadDepartments(visible) {
  if (!visible || departmentsLoading) return
  departmentsLoading = true
  try {
    function normalize(nodes) { return nodes.map(node => ({ ...node, id: String(node.id), children: normalize(node.children || []) })) }
    departments.value = normalize(await api.departmentTree() || [])
    departmentError.value = ''
  } catch {
    departmentError.value = '部门加载失败，请重新打开选择框重试'
  } finally { departmentsLoading = false }
}

const loading = ref(false)
const loadError = ref('')
const rows = ref([])
let loadSequence = 0

const total = ref(0)
const page = reactive({ current: 1, size: 10 })

const query = reactive({ roleName: '', roleCode: '' })

const { syncListRoute, changePage, changePageSize } = useListRouteState({ query, page, reload: load, isLoading: () => loading.value })

async function load() {
  const sequence = ++loadSequence
  const request = nextListRequest()
  if (!canRead.value) { adminRoleIds.value = []; loading.value = false; loadError.value = ''; return }
  loading.value = true
  try {
    const params = await syncListRoute()
    if (!params || sequence !== loadSequence) return
    const data = await api.list(params, request)
    if (sequence !== loadSequence) return
    adminRoleIds.value = data.adminRoleIds || []
    rows.value = Array.isArray(data) ? data : data?.records || data?.rows || data?.list || []
    total.value = Number(Array.isArray(data) ? data.length : data?.total ?? data?.totalCount ?? rows.value.length)

    loadError.value = ''
  } catch (error) {
    if (sequence === loadSequence && error?.code !== 'ERR_CANCELED') {
      adminRoleIds.value = []
      loadError.value = (error?.message || '数据加载失败')
    }
  } finally {
    if (sequence === loadSequence) loading.value = false
  }
}

function search() { page.current = 1; return load() }
function resetSearch() { query.roleName = ''; query.roleCode = ''; return search() }

async function remove(row) {
  if (!canRemove.value || api.isAdminRoleCode(row.roleCode)) return
  try { await ElMessageBox.confirm("确认删除这条角色吗？", '确认删除', { type: 'warning' }) } catch { return }
  try {
    const result = await api.remove(row.roleId)
    if (result === false) { ElMessage.error('删除未完成'); return }
    ElMessage.success('删除成功')
    if (rows.value.length === 1 && page.current > 1) page.current--
    await load()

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

const permissionRef = ref()
function openMenus(row) { if (canMenus.value) return permissionRef.value?.open(row) }
</script>

<style scoped>
.scope-error { color: #a94637; font-size: 13px; }
.scope-hint { margin: 8px 0 0; color: #737373; font-size: 13px; line-height: 1.6; }
.scope-hint.scope-error { color: #a94637; }
.menu-permission-hint { margin: 0 0 16px; color: #737373; font-size: 13px; }
</style>
