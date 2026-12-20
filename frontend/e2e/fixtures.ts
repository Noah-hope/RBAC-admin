import type { Page } from '@playwright/test'
import type {
  AuthUser,
  Role,
  User,
  UserAuthorization,
  Constraint,
  Permission,
  ApiRecord,
} from '../src/api/types'

const grants = [
  'application:login',
  'permission:viewOwn',
  'application:view',
  'application:edit',
  'application:status',
  'application:delete',
  'application:create',
  'permission:create',
  'permission:edit',
  'permission:status',
  'permission:delete',
  'api:manage',
  'role:view',
  'role:create',
  'role:edit',
  'role:status',
  'role:delete',
  'user:view',
  'user:create',
  'user:edit',
  'user:status',
  'user:delete',
  'department:create',
  'department:edit',
  'department:delete',
  'assignment:view',
  'assignment:edit',
  'assignment:batch',
  'constraint:view',
  'constraint:create',
  'constraint:edit',
  'constraint:status',
  'constraint:delete',
]
const roles: Role[] = [
  {
    id: 3,
    name: '课程教师',
    status: 'ACTIVE',
    parentRoleIds: [4],
    permissionIds: [2],
    description: '维护课程',
  },
  {
    id: 4,
    name: '教务成员',
    status: 'ACTIVE',
    parentRoleIds: [],
    permissionIds: [1],
    description: '',
  },
  { id: 5, name: '助教', status: 'ACTIVE', parentRoleIds: [4], permissionIds: [], description: '' },
]
const users: User[] = [
  {
    id: 8,
    username: 'lin',
    name: '林晓',
    phone: '13000000001',
    departmentId: 2,
    status: 'ACTIVE',
    roleIds: [3, 5],
  },
  {
    id: 9,
    username: 'zhao',
    name: '赵明',
    phone: '13000000002',
    departmentId: 3,
    status: 'ACTIVE',
    roleIds: [],
  },
]
const permissionList: Permission[] = [
  {
    id: 1,
    name: '课程管理',
    code: 'course:view',
    applicationId: 7,
    type: 'MENU',
    parentId: null,
    status: 'ACTIVE',
    apiIds: [6],
  },
  {
    id: 2,
    name: '创建课程',
    code: 'course:create',
    applicationId: 7,
    type: 'BUTTON',
    parentId: 1,
    status: 'ACTIVE',
    apiIds: [],
  },
  {
    id: 3,
    name: '登录课程',
    code: 'application:login',
    applicationId: 7,
    type: 'BUTTON',
    parentId: null,
    status: 'ACTIVE',
    apiIds: [],
  },
]
const endpoint = { operationId: 'listCourses', path: '/courses', httpMethod: 'GET' as const }
const apis: ApiRecord[] = [{ id: 6, applicationId: 7, ...endpoint, permissionIds: [1] }]
const auth: UserAuthorization = {
  roles: roles.map((r) => ({
    roleId: r.id,
    roleName: r.name,
    direct: r.id !== 4,
    inherited: r.id === 4,
    effective: true,
    inheritedEffective: r.id === 4,
  })),
  permissions: [
    {
      permissionId: 1,
      applicationId: 7,
      applicationName: '课程系统',
      code: 'course:view',
      name: '课程管理',
      effective: true,
      apis: [endpoint],
      sources: [
        { roleId: 4, roleName: '教务成员', rolePath: [3, 4] },
        { roleId: 4, roleName: '教务成员', rolePath: [5, 4] },
      ],
    },
  ],
}
const rules: Constraint[] = [
  {
    id: 1,
    name: '教师人数',
    status: 'ACTIVE',
    kind: 'CARDINALITY',
    targetType: 'UR',
    memberId: 3,
    maxCount: 10,
    usage: { count: 2, holders: [{ id: 8, name: '林晓' }] },
  },
  {
    id: 2,
    name: '教务岗位',
    status: 'DISABLED',
    kind: 'MUTEX',
    targetType: 'UR',
    memberIds: [3, 5],
  },
]
const list = <T>(items: T[]) => ({ items, page: 1, pageSize: 20, total: items.length })
export async function setup(page: Page, permissions = grants, loggedIn = true) {
  const errors: string[] = []
  const calls: { path: string; method: string; body: unknown; query: URLSearchParams }[] = []
  const identity: AuthUser = {
    subject: '8',
    name: '林晓',
    roles: ['课程教师', '助教'],
    no: 'lin',
    permissions,
  }
  const application = { id: 7, name: '课程系统', code: 'courses', status: 'ACTIVE' }
  if (loggedIn)
    await page.addInitScript(() => sessionStorage.setItem('rbac.access-token', 'session'))
  page.on('pageerror', (e) => errors.push(e.message))
  await page.route(/\/(?:auth|api\/v1)\//, async (route) => {
    const request = route.request()
    const url = new URL(request.url())
    const path = url.pathname.replace(/^\/api\/v1/, '')
    const method = request.method(),
      body = request.postDataJSON()
    calls.push({ path, method, body, query: url.searchParams })
    if (path === '/auth/login')
      return route.fulfill({
        json: { accessToken: 'session', tokenType: 'Bearer', expiresIn: 3600 },
      })
    if (request.headers().authorization !== 'Bearer session') errors.push('missing bearer ' + path)
    if (path === '/auth/logout' || method === 'DELETE') return route.fulfill({ status: 204 })
    if (method !== 'GET') {
      if (path === '/applications/7/status') application.status = body.status
      return route.fulfill({ json: { id: 10, ...body } })
    }
    const data: Record<string, unknown> = {
      '/auth/me': identity,
      '/me/permissions': auth,
      '/me/application-access': { loginAllowed: true, operationIds: ['listCourses'] },
      '/users': list(users),
      '/users/8': users[0],
      '/users/9': users[1],
      '/users/8/authorization': auth,
      '/departments': [
        { id: 3, name: '教研组', parentId: 2 },
        { id: 1, name: '根部门', parentId: null },
        { id: 2, name: '教务处', parentId: 1 },
      ],
      '/roles': list(roles),
      '/roles/3': roles[0],
      '/roles/3/authorization': {
        permissions: [
          { ...auth.permissions[0], sources: auth.permissions[0]!.sources.slice(0, 1) },
        ],
      },
      '/applications': [application],
      '/applications/7/permissions': permissionList,
      '/applications/7/permissions/1': permissionList[0],
      '/applications/7/apis': list(apis),
      '/constraints': list(rules),
      '/constraints/1': rules[0],
      '/constraints/2': rules[1],
    }
    if (!(path in data)) {
      errors.push(path)
      return route.fulfill({ status: 404 })
    }
    return route.fulfill({ json: data[path] })
  })
  return { calls, errors }
}
export const button = (page: Page, name: string) => page.getByRole('button', { name, exact: true })
export const dialog = (page: Page) => page.locator('.el-dialog:visible')
