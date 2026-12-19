import type { Permission, Role, RoleInput } from '../api/types'

/** 预览父角色配置，实际生效状态及完整来源路径以授权查询为准。 */
export function inheritedRoles(roles: Role[], parentIds: number[]) {
  const byId = new Map(roles.map((r) => [r.id, r]))
  const visited = new Map<number, Role>()
  const pending = [...parentIds]
  while (pending.length) {
    const role = byId.get(pending.pop()!)
    if (!role || role.status === 'DISABLED' || visited.has(role.id)) continue
    visited.set(role.id, role)
    pending.push(...role.parentRoleIds)
  }
  return [...visited.values()]
}

export function previewPermissions(
  catalog: Permission[],
  direct: number[],
  parents: Role[],
  self: { id: number; name: string },
) {
  return catalog.flatMap((permission) => {
    const inheritedSources = parents.filter((role) => role.permissionIds.includes(permission.id))
    const isDirect = direct.includes(permission.id)
    if (!isDirect && !inheritedSources.length) return []
    return [
      {
        ...permission,
        acquisition: isDirect ? (inheritedSources.length ? 'BOTH' : 'DIRECT') : 'INHERITED',
        sourceRoles: isDirect ? [self, ...inheritedSources] : inheritedSources,
      },
    ]
  })
}
export function toggleDirect(
  input: RoleInput,
  id: number,
  checked: boolean,
  catalog: Permission[],
  inheritedIds: Set<number>,
): number[] {
  const ids = new Set(input.permissionIds)
  const permission = catalog.find((p) => p.id === id)!
  if (checked) {
    ids.add(id)
    if (permission.parentId && !inheritedIds.has(permission.parentId)) ids.add(permission.parentId)
  } else {
    ids.delete(id)
    if (permission.type === 'MENU' && !inheritedIds.has(id)) {
      for (const child of catalog.filter((p) => p.parentId === id)) ids.delete(child.id)
    }
  }
  return [...ids]
}
export function parentCandidates(roles: Role[], editingId?: number): Role[] {
  const excluded = new Set(editingId === undefined ? [] : [editingId])
  let changed = true
  while (changed) {
    changed = false
    for (const role of roles) {
      if (!excluded.has(role.id) && role.parentRoleIds.some((id) => excluded.has(id))) {
        excluded.add(role.id)
        changed = true
      }
    }
  }
  return roles.filter((role) => !excluded.has(role.id))
}
