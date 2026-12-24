import { describe, expect, it } from 'vitest'
import { inheritedRoles, parentCandidates, previewPermissions, toggleDirect } from './role-config'
import type { Permission, Role } from '../api/types'

function role(id: number, parentRoleIds: number[] = [], permissionIds: number[] = []): Role {
  return { id, name: '角色' + id, parentRoleIds, permissionIds, status: 'ACTIVE', description: '' }
}
const catalog: Permission[] = [
  {
    id: 1,
    name: '课程',
    code: 'course:view',
    applicationId: 2,
    type: 'MENU',
    parentId: null,
    apiIds: [],
    status: 'ACTIVE',
  },
  {
    id: 2,
    name: '新增',
    code: 'course:create',
    applicationId: 2,
    type: 'BUTTON',
    parentId: 1,
    apiIds: [],
    status: 'ACTIVE',
  },
  {
    id: 3,
    name: '登录',
    code: 'application:login',
    applicationId: 2,
    type: 'BUTTON',
    parentId: null,
    apiIds: [],
    status: 'ACTIVE',
  },
]
describe('角色配置', () => {
  it('ROL-06 勾选按钮时自动补选所属菜单，独立按钮无需菜单', () => {
    expect(toggleDirect(role(1), 2, true, catalog, new Set())).toEqual([2, 1])
    expect(toggleDirect(role(1), 3, true, catalog, new Set())).toEqual([3])
  })
  it('ROL-06 取消菜单时一并取消按钮，已继承该菜单时保留按钮', () => {
    const current = role(1, [], [1, 2, 3])
    expect(toggleDirect(current, 1, false, catalog, new Set())).toEqual([3])
    expect(toggleDirect(current, 1, false, catalog, new Set([1]))).toEqual([2, 3])
    expect(toggleDirect(role(1), 2, true, catalog, new Set([1]))).toEqual([2])
  })
  it('ROL-04 候选父角色排除自身和全部后代', () => {
    const roles = [role(1), role(2, [1]), role(3, [2]), role(4)]
    expect(parentCandidates(roles, 1).map((r) => r.id)).toEqual([4])
    expect(parentCandidates(roles)).toEqual(roles)
  })
  it('ROL-06、ROL-07 预览保留直接和继承来源，排除停用角色的授权', () => {
    const roles = [role(1, [], [1]), role(2, [1], [2]), role(3, [], [3])]
    roles[2]!.status = 'DISABLED'
    const parents = inheritedRoles(roles, [2, 3])
    const preview = previewPermissions(catalog, [1], parents, role(4))
    expect(preview.map((p) => p.acquisition)).toEqual(['BOTH', 'INHERITED'])
    expect(preview[0]?.sourceRoles.map((r) => r.id)).toEqual([4, 1])
  })
  it('ROL-04、ROL-06、ROL-07 两条继承路径共享祖先，停用一条路径仍保留另一条提供的菜单', () => {
    const common = role(1, [], [1])
    const left = role(2, [1], [2])
    const right = role(3, [1], [3])
    const parents = [common, left, right]
    const current = role(4, [2, 3], [1])
    const preview = () =>
      previewPermissions(
        catalog,
        current.permissionIds,
        inheritedRoles(parents, current.parentRoleIds),
        current,
      )
    // 这里检查编辑页的授权角色去重，完整路径由授权详情接口另行返回。
    expect(preview()[0]?.sourceRoles.map((s) => s.id)).toEqual([4, 1])
    left.status = 'DISABLED'
    expect(preview().map((p) => p.id)).toEqual([1, 3])
    expect(preview()[0]?.acquisition).toBe('BOTH')
    right.status = 'DISABLED'
    expect(preview().map((p) => [p.id, p.acquisition])).toEqual([[1, 'DIRECT']])
  })
  it('ROL-04 选择父角色时排除停用的后代及其子角色，保留同级和上级', () => {
    const disabled = role(3, [2])
    disabled.status = 'DISABLED'
    const hierarchy = [role(4, [3]), disabled, role(1), role(2, [1]), role(5, [1])]
    expect(parentCandidates(hierarchy, 2).map((r) => r.id)).toEqual([1, 5])
  })
})
