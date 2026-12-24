import { beforeEach, afterEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useSession } from './session'
import { TOKEN_KEY } from '../api/http'

const identity = {
  subject: '9',
  roles: ['助教'],
  permissions: ['user:view'],
  name: '林晓',
  no: 'lin.xiao',
}
beforeEach(() => {
  setActivePinia(createPinia())
  sessionStorage.clear()
})
afterEach(() => vi.unstubAllGlobals())
it('AUT-01、AUT-07 登录权限中心后保存令牌，用新令牌查询身份', async () => {
  vi.stubGlobal('fetch', async (path: string, init: RequestInit) => {
    if (path === '/auth/login') {
      expect(JSON.parse(init.body as string)).toEqual({
        username: 'lin.xiao',
        password: 'secret',
        systems: ['permission-center'],
      })
      return Response.json({ accessToken: 'signed', tokenType: 'Bearer', expiresIn: 7200 })
    }
    expect(path).toBe('/auth/me')
    expect(new Headers(init.headers).get('Authorization')).toBe('Bearer signed')
    return Response.json(identity)
  })
  const session = useSession()
  await session.login('lin.xiao', 'secret')
  expect(session.user).toEqual(identity)
  expect(sessionStorage.getItem(TOKEN_KEY)).toBe('signed')
})
it('AUT-07 恢复会话时从服务端读取当前权限', async () => {
  sessionStorage.setItem(TOKEN_KEY, 'stored')
  vi.stubGlobal('fetch', async () => Response.json(identity))
  const session = useSession()
  await session.restore()
  expect(session.user?.permissions).toEqual(['user:view'])
})
it('ERR-02 恢复会话收到 401 时清除令牌和身份', async () => {
  sessionStorage.setItem(TOKEN_KEY, 'expired')
  vi.stubGlobal('fetch', async () => Response.json({ detail: '已失效' }, { status: 401 }))
  const session = useSession()
  await session.restore()
  expect(sessionStorage.getItem(TOKEN_KEY)).toBeNull()
  expect(session.user).toBeNull()
})
it('AUT-07 恢复会话遇到断网时保留令牌并提示连接失败', async () => {
  sessionStorage.setItem(TOKEN_KEY, 'stored')
  vi.stubGlobal('fetch', async () => {
    throw new TypeError('Failed to fetch')
  })
  const session = useSession()
  await session.restore()
  expect(sessionStorage.getItem(TOKEN_KEY)).toBe('stored')
  expect(session.restoreError).toContain('连接')
})
it('AUT-06 退出请求遇到断网时保留令牌以便重试', async () => {
  sessionStorage.setItem(TOKEN_KEY, 'stored')
  vi.stubGlobal('fetch', async () => {
    throw new TypeError('Failed to fetch')
  })
  await expect(useSession().logout()).rejects.toThrow()
  expect(sessionStorage.getItem(TOKEN_KEY)).toBe('stored')
})
it('AUT-06 服务端确认退出后清除本地令牌', async () => {
  sessionStorage.setItem(TOKEN_KEY, 'stored')
  vi.stubGlobal('fetch', async () => new Response(null, { status: 204 }))
  await useSession().logout()
  expect(sessionStorage.getItem(TOKEN_KEY)).toBeNull()
})
it('AUT-07 没有本标签页令牌时不请求身份，不继承其他存储中的令牌', async () => {
  const fetch = vi.fn()
  vi.stubGlobal('fetch', fetch)
  localStorage.setItem(TOKEN_KEY, 'another-session')
  try {
    const session = useSession()
    await session.restore()
    expect(fetch).not.toHaveBeenCalled()
    expect(session.user).toBeNull()
    expect(sessionStorage.getItem(TOKEN_KEY)).toBeNull()
  } finally {
    localStorage.removeItem(TOKEN_KEY)
  }
})
it('ACC-02、AUT-07 刷新身份后立即按新权限判断我的权限和操作按钮', async () => {
  sessionStorage.setItem(TOKEN_KEY, 'stored')
  const login = ['application:login']
  vi.stubGlobal(
    'fetch',
    vi
      .fn()
      .mockResolvedValueOnce(Response.json({ ...identity, permissions: login }))
      .mockResolvedValueOnce(
        Response.json({ ...identity, permissions: [...login, 'permission:viewOwn', 'role:view'] }),
      )
      .mockResolvedValueOnce(Response.json({ ...identity, permissions: login })),
  )
  const session = useSession()
  await session.restore()
  expect(session.has('permission:viewOwn')).toBe(false)
  await session.refresh()
  expect(session.has('permission:viewOwn')).toBe(true)
  expect(session.has('role:view')).toBe(true)
  expect(session.has('role:edit')).toBe(false)
  await session.refresh()
  expect(session.has('permission:viewOwn')).toBe(false)
  expect(session.has('role:view')).toBe(false)
  expect(sessionStorage.getItem(TOKEN_KEY)).toBe('stored')
})
