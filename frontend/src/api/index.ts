import { allPages, http } from './http'
import type {
  AccessPreview,
  Application,
  ApiInput,
  ApiRecord,
  Constraint,
  ConstraintInput,
  Department,
  Page,
  Permission,
  PermissionInput,
  Role,
  RoleAuthorization,
  RoleInput,
  Status,
  User,
  UserAuthorization,
  UserInput,
} from './types'

export type Params = Record<string, string | number | boolean | undefined>
function query(path: string, params: Params = {}) {
  const search = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== '') search.set(key, String(value))
  })
  return search.size ? `${path}?${search}` : path
}
const get = <T>(path: string, params?: Params) => http.request<T>(query(path, params))
const send = <T>(method: string, path: string, body?: unknown) =>
  http.request<T>(path, { method, ...(body === undefined ? {} : { body: JSON.stringify(body) }) })
const base = '/api/v1'

const applications = base + '/applications'
const users = base + '/users'
const roles = base + '/roles'
const departments = base + '/departments'
const constraints = base + '/constraints'

function save<T>(path: string, id: number | undefined, input: unknown) {
  return id === undefined ? send<T>('POST', path, input) : send<T>('PUT', path + '/' + id, input)
}
function changeStatus<T>(path: string, id: number, status: Status) {
  return send<T>('PATCH', path + '/' + id + '/status', { status })
}

export const api = {
  allApplications: () => get<Application[]>(applications),
  saveApplication: (id: number | undefined, name: string, code: string) =>
    save<Application>(applications, id, id === undefined ? { name, code } : { name }),
  setApplicationStatus: (id: number, status: Status) =>
    changeStatus<Application>(applications, id, status),
  deleteApplication: (id: number) => send<void>('DELETE', applications + '/' + id),

  permissions: (app: number) => get<Permission[]>(`${applications}/${app}/permissions`),
  permission: (app: number, id: number) =>
    get<Permission>(`${applications}/${app}/permissions/${id}`),
  savePermission: (app: number, id: number | undefined, input: PermissionInput) =>
    save<Permission>(`${applications}/${app}/permissions`, id, input),
  setPermissionStatus: (app: number, id: number, status: Status) =>
    changeStatus<Permission>(`${applications}/${app}/permissions`, id, status),
  deletePermission: (app: number, id: number) =>
    send<void>('DELETE', `${applications}/${app}/permissions/${id}`),
  allApis: (app: number) =>
    allPages((page) =>
      get<Page<ApiRecord>>(`${applications}/${app}/apis`, { page, pageSize: 100 }),
    ),
  saveApi: (app: number, id: number | undefined, input: ApiInput) =>
    save<ApiRecord>(`${applications}/${app}/apis`, id, input),
  deleteApi: (app: number, id: number) => send<void>('DELETE', `${applications}/${app}/apis/${id}`),

  roles: (params: Params) => get<Page<Role>>(roles, params),
  allRoles: () => allPages((page) => api.roles({ page, pageSize: 100 })),
  role: (id: number) => get<Role>(roles + '/' + id),
  saveRole: (id: number | undefined, input: RoleInput) => save<Role>(roles, id, input),
  setRoleStatus: (id: number, status: Status) => changeStatus<Role>(roles, id, status),
  deleteRole: (id: number) => send<void>('DELETE', roles + '/' + id),

  departments: () => get<Department[]>(departments),
  saveDepartment: (id: number | undefined, name: string, parentId: number | null) =>
    save<Department>(departments, id, { name, parentId }),
  deleteDepartment: (id: number) => send<void>('DELETE', departments + '/' + id),
  users: (params: Params) => get<Page<User>>(users, params),
  user: (id: number) => get<User>(users + '/' + id),
  createUser: (input: UserInput, initialPassword: string) =>
    send<User>('POST', users, { ...input, initialPassword }),
  updateUser: (id: number, input: UserInput, password?: string) =>
    send<User>('PUT', users + '/' + id, { ...input, password: password || undefined }),
  setUserStatus: (id: number, status: Status) => changeStatus<User>(users, id, status),
  deleteUser: (id: number) => send<void>('DELETE', users + '/' + id),

  replaceRoles: (id: number, roleIds: number[]) =>
    send<User>('PUT', `${users}/${id}/roles`, { roleIds }),
  batchRoles: (action: 'GRANT' | 'REVOKE', userIds: number[], roleIds: number[]) =>
    send<{ changedUserIds: number[] }>('POST', base + '/user-role-assignments', {
      action,
      userIds,
      roleIds,
    }),
  userAuthorization: (id: number) => get<UserAuthorization>(`${users}/${id}/authorization`),
  roleAuthorization: (id: number) => get<RoleAuthorization>(`${roles}/${id}/authorization`),
  mine: () => get<UserAuthorization>(base + '/me/permissions'),
  applicationAccess: (applicationCode: string, operationId?: string) =>
    get<AccessPreview>(base + '/me/application-access', { applicationCode, operationId }),

  constraints: (params: Params) => get<Page<Constraint>>(constraints, params),
  constraint: (id: number) => get<Constraint>(constraints + '/' + id),
  saveConstraint: (id: number | undefined, input: ConstraintInput) =>
    save<Constraint>(constraints, id, input),
  setConstraintStatus: (id: number, status: Status) =>
    changeStatus<Constraint>(constraints, id, status),
  deleteConstraint: (id: number) => send<void>('DELETE', constraints + '/' + id),
}

/** 角色编辑与 RP 约束只在具备读取权限时加载应用目录。 */
export async function loadCatalog() {
  const apps = await api.allApplications()
  return Promise.all(
    apps.map(async (app) => ({ ...app, permissions: await api.permissions(app.id) })),
  )
}
