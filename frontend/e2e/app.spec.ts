import { test, expect } from '@playwright/test'
import { setup, button, dialog } from './fixtures'

test('AUT-01、AUT-07 登录权限中心后返回原页面，刷新恢复身份，退出清除令牌', async ({ page }) => {
  const { calls, errors } = await setup(page, undefined, false)
  await page.goto('/roles')
  await page.getByPlaceholder('请输入用户名').fill('lin')
  const password = page.getByPlaceholder('请输入密码')
  await password.fill('sample')
  await button(page, '显示密码').click()
  await expect(password).toHaveAttribute('type', 'text')
  await page.locator('button[type=submit]').click()
  await expect(page).toHaveURL(/\/roles$/)
  expect(calls[0]?.body).toEqual({
    username: 'lin',
    password: 'sample',
    systems: ['permission-center'],
  })
  await page.reload()
  await expect(page.getByText('课程教师', { exact: true })).toBeVisible()
  await button(page, '退出登录').click()
  await expect(page).toHaveURL(/\/login/)
  expect(await page.evaluate(() => sessionStorage.getItem('rbac.access-token'))).toBeNull()
  expect(calls.some((c) => c.path === '/auth/logout' && c.method === 'POST')).toBeTruthy()
  expect(errors).toEqual([])
})
test('ERR-02 登录失败显示服务端返回的账号或密码错误', async ({ page }) => {
  await setup(page, [], false)
  await page.route('**/auth/login', (r) =>
    r.fulfill({ status: 401, json: { detail: '账号或密码错误' } }),
  )
  await page.goto('/login')
  await page.getByPlaceholder('请输入用户名').fill('lin')
  await page.getByPlaceholder('请输入密码').fill('wrong')
  await page.locator('button[type=submit]').click()
  await expect(page.getByText('账号或密码错误')).toBeVisible()
})
test('ACC-02、UI-04 仅能登录时六个菜单加锁，访问不请求业务数据', async ({ page }) => {
  const { calls } = await setup(page, ['application:login'])
  await page.goto('/')
  await expect(page.locator('nav a')).toHaveCount(6)
  await expect(page.locator('nav .nav-lock')).toHaveCount(6)
  await expect(page.getByText(/当前账号暂时无法使用「我的权限」/)).toBeVisible()
  await expect(button(page, '返回我的权限')).toHaveCount(0)
  await page.getByRole('navigation').getByText('角色管理').click()
  await expect(page.getByText(/当前账号暂时无法使用「角色管理」/)).toBeVisible()
  await page.goto('/me/')
  await expect(page.getByText('暂时无法访问')).toBeVisible()
  await expect(button(page, '预览访问资格')).toHaveCount(0)
  expect(calls.every((c) => c.path === '/auth/me')).toBe(true)
  await button(page, '退出登录').click()
  await expect(page).toHaveURL(/\/login/)
})
test('UI-04 “我的权限”加锁时可从无权页面进入已授权页面', async ({ page }) => {
  const { calls } = await setup(page, ['application:login', 'role:view'])
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/roles')
  await button(page, '打开导航').click()
  const mine = page.getByRole('navigation').getByRole('link', { name: '我的权限' })
  await expect(mine.locator('.nav-lock')).toBeVisible()
  await mine.click()
  await expect(page.getByText('暂时无法访问')).toBeVisible()
  await button(page, '进入角色管理').click()
  await expect(page.getByRole('heading', { name: '角色管理' })).toBeVisible()
  expect(calls.some((c) => c.path.startsWith('/me/'))).toBe(false)
})
test('UI-04、OWN-01、OWN-03 可自查和预览，无权时可返回“我的权限”', async ({ page }) => {
  const { calls } = await setup(page, ['application:login', 'permission:viewOwn'])
  await page.goto('/me')
  await expect(page.locator('nav .nav-lock')).toHaveCount(5)
  await expect(page.locator('.grant-row')).toHaveCount(1)
  await expect(page.getByText('课程教师 → 教务成员', { exact: false })).toBeVisible()
  await expect(page.getByText('助教 → 教务成员', { exact: false })).toBeVisible()
  await page.locator('summary').click()
  await expect(page.getByText('/courses', { exact: true })).toBeVisible()
  await page.locator('#app-code').fill('courses')
  await page.locator('#operation').fill('listCourses')
  await button(page, '预览访问资格').click()
  await expect(page.getByText(/允许调用/)).toBeVisible()
  expect(calls.at(-1)?.query.toString()).toBe('applicationCode=courses&operationId=listCourses')
  await page.getByRole('navigation').getByText('角色管理').click()
  await expect(page.getByText('暂时无法访问')).toBeVisible()
  await button(page, '返回我的权限').click()
  await expect(page.locator('.grant-row')).toHaveCount(1)
  expect(calls.every((c) => c.path === '/auth/me' || c.path.startsWith('/me/'))).toBeTruthy()
})
test('OWN-01、UI-04 撤销本人查看权后刷新，隐藏原内容并停止请求本人接口', async ({ page }) => {
  const permissions = ['application:login', 'permission:viewOwn']
  const { calls } = await setup(page, permissions)
  await page.goto('/me')
  await expect(page.locator('.grant-row')).toHaveCount(1)
  permissions.pop()
  await button(page, '刷新权限').click()
  await expect(page.getByText('暂时无法访问')).toBeVisible()
  await expect(page.locator('.grant-row')).toHaveCount(0)
  await expect(page.locator('nav .nav-lock')).toHaveCount(6)
  expect(calls.map((c) => c.path)).toEqual(['/auth/me', '/me/permissions', '/auth/me'])
})
test('ACC-02、UI-05 只读用户点击或按回车仅提示无权，不打开表单或发请求', async ({ page }) => {
  const { calls } = await setup(page, ['application:view'])
  await page.goto('/applications')
  await button(page, '收起课程管理').click()
  await expect(page.getByText('创建课程')).toHaveCount(0)
  await expect(page.getByText('登录课程')).toBeVisible()
  const create = button(page, '新增应用')
  await expect(create).toHaveCSS('border-top-style', 'dashed')
  await create.press('Enter')
  await expect(page.getByText('当前账号没有此操作权限')).toBeVisible()
  await expect(dialog(page)).toHaveCount(0)
  await page.getByRole('tab', { name: /API 接口清单/ }).click()
  await expect(page.getByText('listCourses')).toBeVisible()
  const count = calls.length
  await button(page, '登记接口').click()
  await button(page, '编辑').click()
  await button(page, '删除').click()
  await expect(dialog(page)).toHaveCount(0)
  await expect(page.locator('.el-message-box')).toHaveCount(0)
  expect(calls).toHaveLength(count)
})
test('APP-02、COM-07 编辑应用只提交名称，停用时单独确认并变更状态', async ({ page }) => {
  const { calls } = await setup(page)
  await page.goto('/applications')
  await button(page, '编辑应用').click()
  await expect(page.locator('#app-code')).toBeDisabled()
  await page.locator('#app-name').fill('教务')
  await button(page, '保存应用').click()
  await expect(dialog(page)).toHaveCount(0)
  expect(calls.find((c) => c.method === 'PUT')?.body).toEqual({ name: '教务' })
  await button(page, '停用应用').click()
  await page.locator('.el-message-box').getByRole('button', { name: '停用应用' }).click()
  await expect(button(page, '启用应用')).toBeVisible()
  expect(calls.find((c) => c.method === 'PATCH')).toMatchObject({
    path: '/applications/7/status',
    body: { status: 'DISABLED' },
  })
})
test('PER-03、API-05 新增独立按钮时可关联已登记接口', async ({ page }) => {
  const { calls } = await setup(page)
  await page.goto('/applications')
  await button(page, '新增权限').click()
  await dialog(page).getByLabel('权限类型').selectOption('BUTTON')
  await dialog(page).getByPlaceholder('例如 课程管理').fill('查看课程')
  await dialog(page).getByPlaceholder('例如 course:delete').fill('course:read')
  await dialog(page).getByLabel('选择已登记的接口').selectOption('6')
  await button(page, '关联已有接口').click()
  await button(page, '保存权限').click()
  await expect(dialog(page)).toHaveCount(0)
  expect(calls.find((c) => c.method === 'POST')).toMatchObject({
    path: '/applications/7/permissions',
    body: { type: 'BUTTON', name: '查看课程', code: 'course:read', parentId: null, apiIds: [6] },
  })
})
test('API-01、API-04、API-06 编辑接口提交全部权限，关联时禁用删除', async ({ page }) => {
  const { calls } = await setup(page)
  await page.goto('/applications')
  await page.getByRole('tab', { name: /API 接口清单/ }).click()
  await expect(button(page, '删除')).toBeDisabled()
  await button(page, '编辑').click()
  await dialog(page)
    .getByRole('checkbox', { name: /创建课程/ })
    .check()
  await button(page, '保存接口').click()
  await expect(dialog(page)).toHaveCount(0)
  expect(calls.find((c) => c.method === 'PUT')?.body).toEqual({
    operationId: 'listCourses',
    path: '/courses',
    httpMethod: 'GET',
    permissionIds: [1, 2],
  })
})
test('ROL-06、UI-02 直接和继承来源可并存，保存失败保留选择并提示原因', async ({ page }) => {
  await setup(page)
  let body
  await page.route('**/api/v1/roles', (r) => {
    if (r.request().method() !== 'POST') return r.fallback()
    body = r.request().postDataJSON()
    return r.fulfill({
      status: 409,
      json: {
        detail: '授权失败',
        violations: [{ ruleId: 6, ruleName: '课程容量', reason: '超过上限' }],
      },
    })
  })
  await page.goto('/roles')
  await button(page, '新增角色').click()
  await page.locator('#role-name').fill('讲师')
  await page.getByLabel('继承 教务成员').check()
  await page.getByLabel('直接配置 创建课程').check()
  await page.getByLabel('直接配置 课程管理').check()
  await button(page, '保存角色').click()
  await expect(dialog(page).getByText(/课程容量.*超过上限/)).toBeVisible()
  await expect(page.getByLabel('直接配置 课程管理')).toBeChecked()
  expect(body).toEqual({ name: '讲师', description: '', permissionIds: [2, 1], parentRoleIds: [4] })
})
test('EFF-04、EFF-05 角色详情按来源展示授权路径和关联接口', async ({ page }) => {
  await setup(page)
  await page.goto('/roles')
  await button(page, '详情').first().click()
  await expect(dialog(page).getByText(/课程教师 → 教务成员/)).toBeVisible()
  await dialog(page).locator('summary').click()
  await expect(dialog(page).getByText('listCourses')).toBeVisible()
})
test('CST-01、CST-04 占用总数包含范围外用户，启用中的规则禁止删除', async ({ page }) => {
  await setup(page)
  await page.goto('/constraints')
  await expect(button(page, '删除').first()).toBeDisabled()
  await button(page, '详情').first().click()
  await expect(dialog(page).getByText(/已占用 2/)).toBeVisible()
  await expect(dialog(page).getByText(/范围外/)).toBeVisible()
})
test('CST-02、CST-06 同一共现规则可选两个前置项，不能选择依赖项自身', async ({ page }) => {
  const { calls } = await setup(page)
  await page.goto('/constraints')
  await button(page, '新增约束').click()
  await page.locator('#rule-name').fill('教师前提')
  await dialog(page).getByLabel('约束类型').selectOption('COOCCURRENCE')
  await dialog(page).getByRole('radio', { name: '选择角色 课程教师' }).check()
  await dialog(page)
    .getByRole('button', { name: /前置项/ })
    .click()
  await expect(dialog(page).getByRole('checkbox', { name: '选择角色 课程教师' })).toBeDisabled()
  await dialog(page).getByRole('checkbox', { name: '教务成员' }).check()
  await dialog(page).getByRole('checkbox', { name: '助教' }).check()
  await button(page, '保存约束').click()
  await expect(dialog(page)).toHaveCount(0)
  expect(calls.find((c) => c.method === 'POST')?.body).toEqual({
    name: '教师前提',
    targetType: 'UR',
    kind: 'COOCCURRENCE',
    dependentId: 3,
    requiredIds: [4, 5],
  })
})
for (const width of [1440, 390]) {
  test('UI-01 六个页面均可导航且无横向溢出，视口宽度 ' + width, async ({ page }) => {
    const { errors } = await setup(page)
    await page.setViewportSize({ width, height: 900 })
    await page.goto('/me')
    for (const title of [
      '应用与权限',
      '角色管理',
      '用户与部门',
      '用户授权',
      '约束管理',
      '我的权限',
    ]) {
      if (width < 900) await button(page, '打开导航').click()
      await page.getByRole('navigation').getByText(title, { exact: true }).click()
      await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()
      await expect(page.locator('.el-table__row,.grant-row').first()).toBeVisible()
      expect(
        await page.evaluate(() => document.documentElement.scrollWidth),
        title,
      ).toBeLessThanOrEqual(width)
    }
    expect(errors).toEqual([])
  })
}

for (const entry of ['登记接口', '权限中添加接口']) {
  test('API-02 ' + entry + '时路径最多接受并提交 512 个字符', async ({ page }) => {
    const { calls } = await setup(page)
    await page.goto('/applications')
    if (entry === '登记接口') {
      await page.getByRole('tab', { name: /API 接口清单/ }).click()
      await button(page, '登记接口').click()
    } else {
      await button(page, '新增权限').click()
      await dialog(page).getByLabel('权限名称').fill('查询课程')
      await dialog(page).getByPlaceholder('例如 course:delete').fill('course:query')
      await button(page, '添加接口').click()
    }
    await dialog(page).getByLabel('接口标识（operationId）').fill('queryCourses')
    const input = dialog(page).getByLabel('请求路径')
    const path = '/' + 'a'.repeat(511)
    await input.fill(path)
    await input.press('End')
    await input.press('b')
    await expect(input).toHaveValue(path)
    await button(page, entry === '登记接口' ? '保存接口' : '保存权限').click()
    await expect(dialog(page)).toHaveCount(0)
    const posts = calls.filter((c) => c.method === 'POST')
    expect(posts[0]).toMatchObject({ path: '/applications/7/apis', body: { path } })
    if (entry === '权限中添加接口') {
      expect(posts[1]).toMatchObject({
        path: '/applications/7/permissions',
        body: { apiIds: [10] },
      })
    }
  })
}

for (const [invalid, valid] of [
  [-1, 0],
  [2147483648, 2147483647],
] as const) {
  test(`CST-05 基数上限拒绝 ${invalid}，改为 ${valid} 后允许提交`, async ({ page }) => {
    const { calls } = await setup(page)
    await page.goto('/constraints')
    await button(page, '新增约束').click()
    await page.locator('#rule-name').fill('登录课程的角色数上限')
    await dialog(page).getByLabel('适用关系').selectOption('RP')
    await dialog(page).getByRole('radio', { name: '选择权限 登录课程' }).check()
    const limit = page.locator('#max-count')
    await limit.fill(String(invalid))
    await button(page, '保存约束').click()
    await expect(page.locator('#max-count:invalid')).toHaveCount(1)
    expect(calls.some((c) => c.method === 'POST')).toBe(false)
    await limit.fill(String(valid))
    await button(page, '保存约束').click()
    await expect(dialog(page)).toHaveCount(0)
    expect(calls.find((c) => c.method === 'POST')).toMatchObject({
      path: '/constraints',
      body: { kind: 'CARDINALITY', targetType: 'RP', memberId: 3, maxCount: valid },
    })
  })
}

test('UI-01 导航在 900 像素时折叠，901 像素时常驻，菜单授权保持一致', async ({ page }) => {
  await setup(page, ['application:login', 'role:view', 'permission:viewOwn'])
  await page.setViewportSize({ width: 901, height: 800 })
  await page.goto('/me')
  const nav = page.getByRole('navigation')
  const open = button(page, '打开导航')
  const locked = nav.locator('a[title="无权限"]')
  const lockedTitles = ['应用与权限', '用户与部门', '用户授权', '约束管理']
  await expect(nav).toBeInViewport()
  await expect(open).toBeHidden()
  await expect(locked).toHaveText(lockedTitles)
  await page.setViewportSize({ width: 900, height: 800 })
  await expect(nav).not.toBeInViewport()
  await open.click()
  await expect(nav).toBeInViewport()
  await expect(locked).toHaveText(lockedTitles)
  await button(page, '关闭导航').click()
  await expect(nav).not.toBeInViewport()
  await open.click()
  await nav.getByRole('link', { name: '角色管理' }).click()
  await expect(page.getByRole('heading', { name: '角色管理' })).toBeVisible()
  await expect(nav).not.toBeInViewport()
})

for (const [path, placeholder, api, limit] of [
  ['/organization', '搜索姓名或用户名', '/users', 100],
  ['/assignments', '搜索姓名或用户名', '/users', 100],
  ['/roles', '请输入角色名称', '/roles', 100],
  ['/constraints', '搜索约束名称', '/constraints', 128],
] as const) {
  test(`UI-03 ${path} 搜索框保留前 ${limit} 个字符并按该值查询`, async ({ page }) => {
    const { calls } = await setup(page)
    await page.goto(path)
    const input = page.getByPlaceholder(placeholder)
    const keyword = '课'.repeat(limit)
    await input.fill(keyword)
    await input.press('End')
    await input.press('x')
    await expect(input).toHaveValue(keyword)
    await input.press('Enter')
    await expect
      .poll(() => calls.find((c) => c.path === api && c.query.has('keyword'))?.query.get('keyword'))
      .toBe(keyword)
  })
}

test('UI-05 无权操作提示保留至 3499 毫秒，3500 毫秒时开始消失', async ({ page }) => {
  await setup(page, ['application:view'])
  await page.clock.install({ time: new Date('2026-01-01T00:00:00Z') })
  await page.goto('/applications')
  const create = button(page, '新增应用')
  await expect(create).toBeVisible()
  await page.clock.pauseAt(new Date('2026-01-01T00:01:00Z'))
  await create.press('Enter')
  const message = page.getByRole('alert').filter({ hasText: '当前账号没有此操作权限' })
  await expect(message).toBeVisible()
  await page.clock.runFor(3499)
  await expect(message).toBeVisible()
  await expect(message).not.toHaveClass(/leave-active/)
  await page.clock.runFor(1)
  await expect(message).toHaveClass(/leave-active/)
  await page.clock.resume()
  await expect(message).toBeHidden()
})

test('API-05 权限保存失败后新接口仍未关联，可从清单再次选用', async ({ page }) => {
  const { calls } = await setup(page)
  await page.goto('/applications')
  await button(page, '新增权限').click()
  let rejected: unknown
  await page.route(
    '**/api/v1/applications/7/permissions',
    (route) => {
      rejected = route.request().postDataJSON()
      return route.fulfill({ status: 409, json: { detail: '权限标识已存在' } })
    },
    { times: 1 },
  )
  await dialog(page).getByLabel('权限名称').fill('查询课程')
  await dialog(page).getByPlaceholder('例如 course:delete').fill('course:view')
  await button(page, '添加接口').click()
  await dialog(page).getByLabel('接口标识（operationId）').fill('queryCourses')
  await dialog(page).getByLabel('请求路径').fill('/courses/search')
  await button(page, '保存权限').click()
  await expect(dialog(page).getByText('权限标识已存在')).toBeVisible()
  expect(rejected).toMatchObject({ apiIds: [10] })
  await button(page, '取消').click()
  await page.getByRole('tab', { name: /API 接口清单/ }).click()
  const api = page.getByRole('row').filter({ hasText: 'queryCourses' })
  await expect(api.getByText('未关联')).toBeVisible()
  await page.getByRole('tab', { name: /权限目录/ }).click()
  await button(page, '新增权限').click()
  await dialog(page).getByLabel('权限名称').fill('查询课程')
  await dialog(page).getByPlaceholder('例如 course:delete').fill('course:query')
  await dialog(page).getByLabel('选择已登记的接口').selectOption('10')
  await button(page, '关联已有接口').click()
  await button(page, '保存权限').click()
  await expect(dialog(page)).toHaveCount(0)
  expect(calls.filter((c) => c.method === 'POST')).toMatchObject([
    { path: '/applications/7/apis', body: { operationId: 'queryCourses', permissionIds: [] } },
    { path: '/applications/7/permissions', body: { code: 'course:query', apiIds: [10] } },
  ])
})
