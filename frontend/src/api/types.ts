export type Status = 'ACTIVE' | 'DISABLED'
export type ManagementRole = 'TOTAL_ADMIN' | 'DEPARTMENT_ADMIN' | 'NONE'
export interface Page<T> {
  items: T[]
  page: number
  pageSize: number
  total: number
}
export interface Ref {
  id: number
  name: string
}
export interface AuthUser {
  subject: string
  roles: string[]
  permissions: string[]
  name: string
  no: string
  id: number
  departmentId: number | null
  managementRole: ManagementRole
}
export interface LoginResult {
  accessToken: string
  tokenType: 'Bearer'
  expiresIn: number
}
export interface Application extends Ref {
  code: string
  status?: Status
}
export interface Permission extends Ref {
  applicationId: number
  code: string
  type: 'MENU' | 'BUTTON' | 'LOGIN'
  parentId: number | null
  status?: Status
  available?: boolean
}
export interface CatalogApplication extends Application {
  permissions: Permission[]
}
export interface Catalog {
  applications: CatalogApplication[]
}
export interface ApiRecord {
  id: number
  applicationId: number
  operationId: string
  httpMethod: string
  path: string
  permissionIds: number[]
}
export type ApiInput = Pick<ApiRecord, 'operationId' | 'httpMethod' | 'path'>
export interface PermissionDetails extends Permission {
  apis: ApiRecord[]
  loginEndpoint?: AuthorizationEndpoint | null
}
export interface Menu extends Ref {
  code: string
  status?: Status
  available?: boolean
  buttons: (Ref & { code: string; status?: Status; available?: boolean })[]
}
export interface PermissionTree {
  applicationId: number
  applicationName: string
  status?: Status
  loginPermission?: PermissionDetails | null
  menus: Menu[]
}
export interface EffectivePermission extends Permission {
  acquisition: 'DIRECT' | 'INHERITED' | 'BOTH'
  sourceRoles: Ref[]
}
export interface RoleSummary extends Ref {
  description: string
  status?: Status
  roleType: 'BUSINESS' | 'TOTAL_ADMIN' | 'DEPARTMENT_ADMIN'
  applications: { applicationId: number; applicationName: string; permissionCount: number }[]
  inheritedRoles: Ref[]
  inheritedByRoles: Ref[]
  directPermissionCount: number
  effectivePermissionCount: number
}
export interface RoleDetails extends RoleSummary {
  permissionIds: number[]
  effectivePermissions: EffectivePermission[]
  assignedUserCount: number
  authorizedApplications?: AuthorizationApplication[]
}
export interface RoleInput {
  name: string
  description: string
  permissionIds: number[]
  inheritedRoleIds: number[]
}
export interface Department extends Ref {
  parentId: number | null
  children: Department[]
}
export interface User extends Ref {
  username: string
  phone?: string | null
  department: Ref | null
  status: 'ACTIVE' | 'DISABLED'
  departmentAdministrator: boolean
  businessRoles: Ref[]
}
export interface UserInput {
  name: string
  username: string
  departmentId: number
  status: 'ACTIVE' | 'DISABLED'
  departmentAdministrator?: boolean
  initialPassword?: string
  phone?: string | null
}
export interface MyPermissions {
  authorization?: AuthorizationSnapshot
  businessRoles: Ref[]
  applications: {
    applicationId: number
    applicationName: string
    applicationCode: string
    menus: (Menu & {
      sourceRoles: Ref[]
      buttons: (Ref & { code: string; sourceRoles: Ref[] })[]
    })[]
  }[]
}
export type RequestStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'SATISFIED' | 'WITHDRAWN'
export interface PermissionRequest {
  id: number
  applicantUserId: number
  applicantName: string
  applicantDepartmentId: number | null
  permission: Permission
  reason: string
  status: RequestStatus
  reviewerUserId: number | null
  approvedRoleId: number | null
  createdAt: string
  reviewedAt: string | null
  approvalRoles?: { role: RoleDetails; selectable: boolean; extraPermissionIds: number[] }[]
}
export interface RequestablePermissions {
  applications: (Application & { groups: { menu: Permission; permissions: Permission[] }[] })[]
}
export interface RoleRequest {
  id: number
  applicantUserId: number
  applicantName: string
  name: string
  description: string
  permissionIds: number[]
  inheritedRoles: (Ref & { exists: boolean })[]
  status: 'PENDING' | 'APPROVED' | 'REJECTED'
  reviewerUserId: number | null
  createdRoleId: number | null
  createdAt: string
  reviewedAt: string | null
  effectivePermissions?: EffectivePermission[] | null
}
export interface OperationLog {
  id: number
  occurredAt: string
  actorName: string
  action: string
  targetNames: string[]
  detail: string
  result: string
}

export interface AuthorizationEndpoint {
  kind: 'BUSINESS' | 'UNIFIED_LOGIN'
  operationId: string
  httpMethod: string
  path: string
  apiId?: number
}
export interface AuthorizationPermission extends Permission {
  effective: boolean
  directSourceRoles: Ref[]
  inheritedSourceRoles: Ref[]
  accountDefault: boolean
  apis: AuthorizationEndpoint[]
}
export interface AuthorizationApplication {
  applicationId: number
  applicationCode: string
  applicationName: string
  permissions: AuthorizationPermission[]
}
export interface AuthorizationRole extends Ref {
  directAssigned: boolean
  inherited: boolean
  inheritanceEffective: boolean
  effective: boolean
}
export interface AuthorizationSnapshot {
  roles: AuthorizationRole[]
  applications: AuthorizationApplication[]
}
export interface UserAuthorization {
  user: Pick<User, 'id' | 'username' | 'name' | 'department' | 'status'>
  authorization: AuthorizationSnapshot
}
export type ConstraintType = 'CARDINALITY' | 'MUTUAL_EXCLUSION' | 'CO_OCCURRENCE'
export type ConstraintRelation = 'USER_ROLE' | 'ROLE_PERMISSION'
export interface ConstraintMember extends Ref {
  applicationId?: number
  applicationName?: string
}
export interface ConstraintSummary extends Ref {
  type: ConstraintType
  relation: ConstraintRelation
  status: Status
  dependentMember?: ConstraintMember
  prerequisiteMembers?: ConstraintMember[]
}
export interface ConstraintDetail extends ConstraintSummary {
  members?: ConstraintMember[]
  usage?: { limit: number; used: number; holders: Page<Ref> } | null
}
export type ConstraintInput = Pick<ConstraintSummary, 'name' | 'relation' | 'status'> &
  (
    | { type: 'CARDINALITY'; memberIds: [number]; limit: number }
    | { type: 'MUTUAL_EXCLUSION'; memberIds: number[] }
    | { type: 'CO_OCCURRENCE'; dependentMemberId: number; prerequisiteMemberIds: number[] }
  )
export interface ApiOption {
  operationId: string
  httpMethod: string
}
export interface ApplicationAccess {
  applicationCode: string
  loginAllowed: boolean
  apiOptions?: Page<ApiOption>
  operationId?: string
  apiAllowed?: boolean
}
