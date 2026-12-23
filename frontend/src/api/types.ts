export type Status = 'ACTIVE' | 'DISABLED'
export interface Page<T> {
  items: T[]
  page: number
  pageSize: number
  total: number
}

export interface AuthUser {
  subject: string
  roles: string[]
  permissions: string[]
  name: string
  no: string
}
export interface LoginResult {
  accessToken: string
  tokenType: 'Bearer'
  expiresIn: number
}
export interface Department {
  id: number
  name: string
  parentId: number | null
}
export interface UserInput {
  username: string
  name: string
  phone: string
  departmentId: number
}
export interface User extends UserInput {
  id: number
  status: Status
  roleIds: number[]
}
export interface RoleInput {
  name: string
  description: string
  parentRoleIds: number[]
  permissionIds: number[]
}
export interface Role extends RoleInput {
  id: number
  status: Status
}
export interface Application {
  id: number
  name: string
  code: string
  status: Status
}
export interface PermissionInput {
  name: string
  code: string
  type: 'MENU' | 'BUTTON'
  parentId: number | null
  apiIds: number[]
}
export interface Permission extends PermissionInput {
  id: number
  applicationId: number
  status: Status
}
export const methods = ['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'HEAD', 'OPTIONS'] as const
export interface Endpoint {
  operationId: string
  httpMethod: (typeof methods)[number]
  path: string
}
export interface ApiInput extends Endpoint {
  permissionIds: number[]
}
export interface ApiRecord extends ApiInput {
  id: number
  applicationId: number
}
export interface AuthorizationRole {
  roleId: number
  roleName: string
  direct: boolean
  inherited: boolean
  effective: boolean
  inheritedEffective: boolean
}
export interface PermissionGrant {
  permissionId: number
  applicationId: number
  applicationName: string
  name: string
  code: string
  effective: boolean
  sources: { roleId: number; roleName: string; rolePath: number[] }[]
  apis: Endpoint[]
}
export interface RoleAuthorization {
  permissions: PermissionGrant[]
}
export interface UserAuthorization extends RoleAuthorization {
  roles: AuthorizationRole[]
}
export interface AccessPreview {
  loginAllowed: boolean
  operationIds: string[]
}
export type TargetType = 'UR' | 'RP'
interface HolderSummary {
  count: number
  holders: { id: number; name: string }[]
}
export interface ConstraintConflicts extends HolderSummary {
  targetType: TargetType
}
export interface ConstraintViolation {
  ruleId: number
  ruleName: string
  reason: string
  conflicts?: ConstraintConflicts
}
interface ConstraintBase {
  name: string
  targetType: TargetType
}
interface Cardinality {
  kind: 'CARDINALITY'
  memberId: number
  maxCount: number
}
type GroupRule =
  | { kind: 'MUTEX'; memberIds: number[] }
  | { kind: 'COOCCURRENCE'; dependentId: number; requiredIds: number[] }
export type ConstraintInput = ConstraintBase & (Cardinality | GroupRule)
export type Constraint = ConstraintBase & { id: number; status: Status } & (
    | (Cardinality & { usage: HolderSummary })
    | GroupRule
  )
