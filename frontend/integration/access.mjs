// IT-27 · ACC-02、UI-01、UI-04、UI-05。两个专用账号分别代表仅能登录和可查看应用的状态。
// 直接运行 node frontend/integration/access.mjs，不使用本地浏览器套件的模拟接口或测试数据。
const env = process.env
const required = [
  'IT_RBAC_URLS',
  'IT_LOGIN_ONLY',
  'IT_LOGIN_ONLY_PASSWORD',
  'IT_READ_ONLY',
  'IT_READ_ONLY_PASSWORD',
]
const button = (page, name) => page.getByRole('button', { name, exact: true })
let stage = '校验测试配置'

function combinedEntry() {
  const entries = env.IT_RBAC_URLS.split(',').map((value) => new URL(value.trim()))
  if (
    entries.length !== 4 ||
    entries.some(
      (url) =>
        !['https:', 'http:'].includes(url.protocol) ||
        url.username ||
        url.password ||
        url.pathname !== '/' ||
        url.search ||
        url.hash,
    ) ||
    env.IT_LOGIN_ONLY === env.IT_READ_ONLY
  ) {
    throw new Error('需提供四个入口地址和两个不同的账号')
  }
  return entries[3].origin
}

async function lockedMenus(page, expect) {
  stage = '仅登录账号的六个菜单及角色管理访问限制'
  const nav = page.getByRole('navigation')
  const locks = nav.locator('a[title="无权限"] .nav-lock')
  await expect(nav.getByRole('link')).toHaveCount(6)
  await expect(locks).toHaveCount(6)
  await nav.getByRole('link', { name: '角色管理' }).click()
  await expect(page.getByRole('heading', { name: '暂时无法访问' })).toBeVisible()
  await expect(page.getByText(/当前账号暂时无法使用「角色管理」/)).toBeVisible()

  stage = '直接进入我的权限及 901 / 900 像素导航切换'
  await page.goto('/me/')
  await expect(page.getByRole('heading', { name: '暂时无法访问' })).toBeVisible()
  await expect(page.getByText(/当前账号暂时无法使用「我的权限」/)).toBeVisible()
  await expect(nav).toBeInViewport()
  await expect(button(page, '打开导航')).toBeHidden()
  await expect(locks).toHaveCount(6)
  await page.setViewportSize({ width: 900, height: 800 })
  await expect(nav).not.toBeInViewport()
  await button(page, '打开导航').click()
  await expect(nav).toBeInViewport()
  await expect(locks).toHaveCount(6)
  await button(page, '关闭导航').click()
  await expect(nav).not.toBeInViewport()
}

async function deniedCreate(page, expect) {
  stage = '查看应用列表并点击无权的新增按钮'
  const [list] = await Promise.all([
    page.waitForResponse((response) => new URL(response.url()).pathname === '/api/v1/applications'),
    page.getByRole('navigation').getByRole('link', { name: '应用与权限' }).click(),
  ])
  expect(list.status()).toBe(200)
  const create = button(page, '新增应用')
  await expect(create).toHaveCSS('border-top-style', 'dashed')
  await create.click()
  await expect(page.getByText('当前账号没有此操作权限', { exact: true })).toBeVisible()
  await expect(page.getByRole('dialog')).toHaveCount(0)
  await expect(page.locator('.el-message-box')).toHaveCount(0)
}

async function checkAccount(browser, baseURL, expect, loginOnly) {
  const key = loginOnly ? 'IT_LOGIN_ONLY' : 'IT_READ_ONLY'
  const context = await browser.newContext({
    baseURL,
    viewport: { width: 901, height: 800 },
    serviceWorkers: 'block',
  })
  const page = await context.newPage()
  page.setDefaultTimeout(15000)
  let reads = 0
  let writes = 0
  try {
    // 读请求直达真实服务。若页面误发业务写请求，拦截并判失败，防止改动集群数据。
    await page.route('**/api/v1/**', (route) => {
      if (route.request().method() === 'GET') {
        reads++
        return route.continue()
      }
      writes++
      return route.abort()
    })
    stage = loginOnly ? '仅登录账号认证' : '应用只读账号认证'
    await page.goto('/login')
    expect(new URL(page.url()).origin).toBe(baseURL)
    await page.getByPlaceholder('请输入用户名').fill(env[key])
    await page.getByPlaceholder('请输入密码').fill(env[key + '_PASSWORD'])
    const [identity] = await Promise.all([
      page.waitForResponse((response) => new URL(response.url()).pathname === '/auth/me'),
      page.locator('button[type=submit]').click(),
    ])
    expect(identity.status()).toBe(200)
    const { no, permissions } = await identity.json()
    await expect(button(page, '退出登录')).toBeVisible()
    expect(no).toBe(env[key])
    if (loginOnly) {
      expect(permissions).toEqual(['application:login'])
      await lockedMenus(page, expect)
      expect(reads).toBe(0)
    } else {
      expect(permissions).toContain('application:view')
      expect(permissions).not.toContain('application:create')
      await deniedCreate(page, expect)
    }
    expect(writes).toBe(0)
    stage = '退出当前测试会话'
  } finally {
    try {
      if (await button(page, '退出登录').isVisible()) {
        await button(page, '退出登录').click()
        await expect(page).toHaveURL(/\/login$/)
      }
    } finally {
      await context.close()
    }
  }
}

async function run() {
  if (env.IT_RUN !== '1' || required.some((key) => !env[key])) {
    console.log('IT-27 SKIP 未显式启用或缺少入口及测试账号配置')
    return
  }
  const baseURL = combinedEntry()
  stage = '启动 Playwright 和本机 Chrome'
  const { chromium, expect } = await import('@playwright/test')
  const browser = await chromium.launch({ channel: 'chrome', headless: true })
  try {
    await checkAccount(browser, baseURL, expect, true)
    await checkAccount(browser, baseURL, expect, false)
  } finally {
    await browser.close()
  }
  console.log('IT-27 PASS 受限页未请求业务数据，导航切换正常，新增被拒且未提交')
}

run().catch(() => {
  // 浏览器错误可能带有表单值或响应内容，只输出失败阶段。
  console.error(`IT-27 FAIL ${stage}`)
  process.exitCode = 1
})
