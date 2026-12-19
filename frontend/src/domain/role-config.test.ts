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
  it('新增按钮自动补齐其所属菜单，独立按钮无需菜单', () => {
    expect(toggleDirect(role(1), 2, true, catalog, new Set())).toEqual([2, 1])
    expect(toggleDirect(role(1), 3, true, catalog, new Set())).toEqual([3])
  })
  it('移除菜单时同步取消依赖它的直接按钮，继承菜单仍可支撑按钮', () => {
    const current = role(1, [], [1, 2, 3])
    expect(toggleDirect(current, 1, false, catalog, new Set())).toEqual([3])
    expect(toggleDirect(current, 1, false, catalog, new Set([1]))).toEqual([2, 3])
    expect(toggleDirect(role(1), 2, true, catalog, new Set([1]))).toEqual([2])
  })
  it('排除自身和全部后代作为候选父角色', () => {
    const roles = [role(1), role(2, [1]), role(3, [2]), role(4)]
    expect(parentCandidates(roles, 1).map((r) => r.id)).toEqual([4])
    expect(parentCandidates(roles)).toEqual(roles)
  })
  it('预览多层继承时保留直接和间接配置，排除通过停用角色的继承', () => {
    const roles = [role(1, [], [1]), role(2, [1], [2]), role(3, [], [3])]
    roles[2]!.status = 'DISABLED'
    const parents = inheritedRoles(roles, [2, 3])
    const preview = previewPermissions(catalog, [1], parents, role(4))
    expect(preview.map((p) => p.acquisition)).toEqual(['BOTH', 'INHERITED'])
    expect(preview[0]?.sourceRoles.map((r) => r.id)).toEqual([4, 1])
  })
})
