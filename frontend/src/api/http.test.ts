import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { allPages, ApiError, http, TOKEN_KEY } from './http'

beforeEach(() => {
  sessionStorage.clear()
  http.onUnauthorized = vi.fn()
})
afterEach(() => vi.unstubAllGlobals())
describe('HTTP 请求与响应处理', () => {
  it('AUT-03 查询角色时携带当前令牌，返回完整分页数据', async () => {
    sessionStorage.setItem(TOKEN_KEY, 'live-token')
    vi.stubGlobal('fetch', async (path: string, init: RequestInit) => {
      expect(path).toBe('/api/v1/roles')
      expect(new Headers(init.headers).get('Authorization')).toBe('Bearer live-token')
      return Response.json({ items: [{ id: 7 }], page: 1, pageSize: 20, total: 1 })
    })
    expect(await http.request('/api/v1/roles')).toEqual({
      items: [{ id: 7 }],
      page: 1,
      pageSize: 20,
      total: 1,
    })
  })
  it('AUT-03 登录请求不发送旧令牌，成功后读取新令牌', async () => {
    sessionStorage.setItem(TOKEN_KEY, 'old-token')
    vi.stubGlobal('fetch', async (_path: string, init: RequestInit) => {
      expect(new Headers(init.headers).has('Authorization')).toBe(false)
      expect(new Headers(init.headers).get('Content-Type')).toBe('application/json')
      return Response.json({ accessToken: 'fresh', tokenType: 'Bearer', expiresIn: 7200 })
    })
    expect(
      await http.request('/auth/login', { method: 'POST', body: '{}', anonymous: true }),
    ).toHaveProperty('accessToken', 'fresh')
  })
  it('COM-09 退出返回 204 时不解析空响应体', async () => {
    vi.stubGlobal('fetch', async () => new Response(null, { status: 204 }))
    await expect(http.request('/auth/logout', { method: 'POST' })).resolves.toBeUndefined()
  })
  it('ERR-02 已认证请求收到 401 时触发会话失效处理', async () => {
    sessionStorage.setItem(TOKEN_KEY, 'expired')
    let expired = false
    http.onUnauthorized = () => {
      expired = true
    }
    vi.stubGlobal('fetch', async () => Response.json({ detail: '会话失效' }, { status: 401 }))
    await expect(http.request('/auth/me')).rejects.toMatchObject({
      status: 401,
      message: '会话失效',
    })
    expect(expired).toBe(true)
  })
  it('ERR-03 收到 403 时保留有效令牌和服务端拒绝原因', async () => {
    sessionStorage.setItem(TOKEN_KEY, 'valid')
    let expired = false
    http.onUnauthorized = () => {
      expired = true
    }
    vi.stubGlobal('fetch', async () =>
      Response.json({ detail: '超出部门管理范围' }, { status: 403 }),
    )
    await expect(http.request('/api/v1/users')).rejects.toMatchObject({
      status: 403,
      message: '超出部门管理范围',
    })
    expect(expired).toBe(false)
    expect(sessionStorage.getItem(TOKEN_KEY)).toBe('valid')
  })
  it('CST-10 批量授权失败时逐条显示规则名称和原因', async () => {
    vi.stubGlobal('fetch', async () =>
      Response.json(
        {
          code: 'CONSTRAINT_VIOLATION',
          detail: '操作违反已启用的约束。',
          violations: [
            {
              ruleId: 1,
              ruleName: '课程管理员人数上限',
              reason: '人数超限',
            },
            { ruleId: 2, ruleName: '岗位互斥', reason: '不能兼任' },
          ],
        },
        { status: 409 },
      ),
    )
    await expect(http.request('/api/v1/user-role-assignments')).rejects.toMatchObject({
      status: 409,
      message: '操作违反已启用的约束。\n「课程管理员人数上限」人数超限\n「岗位互斥」不能兼任',
    })
  })
  it('CST-03 保留规则冲突明细，通用提示只列规则名和原因', async () => {
    const detail = '操作违反已启用的约束。'
    const violations = [
      {
        ruleId: 5,
        ruleName: '教师限额',
        reason: '超过上限',
        conflicts: { targetType: 'UR', count: 3, holders: [{ id: 7, name: '王芳' }] },
      },
      { ruleId: 8, ruleName: '岗位互斥', reason: '不能兼任' },
    ]
    vi.stubGlobal('fetch', async () =>
      Response.json({ code: 'CONSTRAINT_VIOLATION', detail, violations }, { status: 409 }),
    )
    await expect(http.request('/api/v1/constraints/5', { method: 'PUT' })).rejects.toMatchObject({
      status: 409,
      detail,
      violations,
      message: '操作违反已启用的约束。\n「教师限额」超过上限\n「岗位互斥」不能兼任',
    })
  })
  it('UI-02 代理返回非 JSON 的 502 响应时抛出请求错误', async () => {
    vi.stubGlobal('fetch', async () => new Response('Bad Gateway', { status: 502 }))
    await expect(http.request('/api/v1/roles')).rejects.toBeInstanceOf(ApiError)
  })
  it('COM-05 逐页读取选项，合并末页的剩余记录', async () => {
    const pages = [
      { items: [1, 2], page: 1, pageSize: 2, total: 3 },
      { items: [3], page: 2, pageSize: 2, total: 3 },
    ]
    expect(await allPages(async (page) => pages[page - 1]!)).toEqual([1, 2, 3])
  })
  it('ERR-02 旧令牌的 401 迟到时不清除已切换的新会话', async () => {
    sessionStorage.setItem(TOKEN_KEY, 'old')
    vi.stubGlobal('fetch', async (_url: string, init: RequestInit) => {
      expect(new Headers(init.headers).get('Authorization')).toBe('Bearer old')
      sessionStorage.setItem(TOKEN_KEY, 'new')
      return Response.json({ detail: '旧会话已失效' }, { status: 401 })
    })
    await expect(http.request('/auth/me')).rejects.toMatchObject({ status: 401 })
    expect(http.onUnauthorized).not.toHaveBeenCalled()
    expect(sessionStorage.getItem(TOKEN_KEY)).toBe('new')
  })
  it('COM-05 首次查询无匹配项时返回空集合，不继续读取下一页', async () => {
    const load = vi.fn(async () => ({ items: [], page: 1, pageSize: 20, total: 0 }))
    expect(await allPages(load)).toEqual([])
    expect(load).toHaveBeenCalledExactlyOnceWith(1)
  })
})
