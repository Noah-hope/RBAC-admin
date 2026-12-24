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

test('AUT-01、AUT-07 登录拦截空白用户名和空密码，32 字符用户名登录后默认进入我的权限', async ({
  page,
}) => {
  const { calls } = await setup(page, undefined, false)
  await page.goto('/login')
  const user = page.getByLabel('用户名')
  const password = page.getByPlaceholder('请输入密码')
  const submit = page.locator('button[type=submit]')
  await password.fill('x')
  for (const invalid of ['', '   ', 'lin xiao', ' lin', 'lin ']) {
    await user.fill(invalid)
    await submit.click()
    await expect(user).toBeFocused()
  }
  const name = 'a'.repeat(32)
  await user.fill(name)
  await user.press('End')
  await user.press('b')
  await expect(user).toHaveValue(name)
  await password.clear()
  await submit.click()
  await expect(password).toBeFocused()
  expect(calls).toHaveLength(0)
  await password.fill('x')
  await submit.click()
  await expect(page).toHaveURL(/\/me$/)
  expect(calls[0]?.body).toEqual({ username: name, password: 'x', systems: ['permission-center'] })
  expect(await page.evaluate(() => sessionStorage.getItem('rbac.access-token'))).toBe('session')
  await page.goto('/login')
  await expect(page).toHaveURL(/\/me$/)
  expect(calls.filter((c) => c.path === '/auth/login')).toHaveLength(1)
})

test('AUT-07 恢复会话断网后重试，保留原令牌并返回原页面', async ({ page }) => {
  const { calls, errors } = await setup(page)
  await page.route('**/auth/me', (route) => route.abort('internetdisconnected'), { times: 1 })
  await page.goto('/roles')
  await expect(page.getByRole('alert')).toContainText('无法连接服务')
  expect(await page.evaluate(() => sessionStorage.getItem('rbac.access-token'))).toBe('session')
  await button(page, '重试恢复会话').click()
  await expect(page.getByRole('heading', { name: '角色管理' })).toBeVisible()
  await expect(page.getByRole('alert')).toHaveCount(0)
  expect(calls.map((c) => c.path)).toEqual(['/auth/me', '/roles'])
  expect(errors).toEqual([])
})

test('ERR-02、ERR-03、ACC-03 已打开页面收到 403 保留身份并提示，收到 401 清除令牌并转到登录页', async ({
  page,
}) => {
  await setup(page)
  await page.goto('/roles')
  const edit = button(page, '编辑').first()
  await expect(edit).toBeVisible()
  // 同一页面的按钮仍可见，下一次请求由服务端按最新授权或会话状态拒绝。
  for (const status of [403, 401]) {
    await page.route(
      '**/api/v1/roles/3',
      (r) =>
        r.fulfill({
          status,
          json: { detail: status === 403 ? '已撤销角色编辑权限' : '会话已过期' },
        }),
      { times: 1 },
    )
    await edit.click()
    if (status === 403) {
      await expect(page.getByRole('alert')).toContainText('已撤销角色编辑权限')
      await expect(dialog(page)).toHaveCount(0)
      await expect(page).toHaveURL(/\/roles$/)
      expect(await page.evaluate(() => sessionStorage.getItem('rbac.access-token'))).toBe('session')
    } else {
      await expect(page).toHaveURL(/\/login\?redirect=/)
      expect(new URL(page.url()).searchParams.get('redirect')).toBe('/roles')
      expect(await page.evaluate(() => sessionStorage.getItem('rbac.access-token'))).toBeNull()
    }
  }
})

test('AUT-07、UI-04、ACC-02 登录后目标菜单加锁，提示联系管理员并按导航顺序进入首个有权页面', async ({
  page,
}) => {
  const { calls } = await setup(page, ['application:login', 'constraint:view', 'role:view'])
  await page.goto('/login')
  await expect(page).toHaveURL(/\/me$/)
  await expect(page.getByText('当前账号暂时无法使用「我的权限」。请联系管理员。')).toBeVisible()
  expect(calls.map((c) => c.path)).toEqual(['/auth/me'])
  await button(page, '进入角色管理').click()
  await expect(page.getByRole('heading', { name: '角色管理' })).toBeVisible()
})

test('UI-01、UI-05 窄屏通过遮罩收起导航，无权按钮按空格后在右下角提示且不提交', async ({
  page,
}) => {
  const { calls } = await setup(page, ['application:login', 'role:view'])
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/roles')
  await button(page, '打开导航').click()
  await expect(page.getByRole('navigation')).toBeInViewport()
  await button(page, '关闭导航').click({ position: { x: 380, y: 400 } })
  await expect(page.getByRole('navigation')).not.toBeInViewport()
  const create = button(page, '新增角色')
  await expect(create).toHaveCSS('border-top-style', 'dashed')
  await create.press('Space')
  const alert = page.getByRole('alert').filter({ hasText: '当前账号没有此操作权限' })
  await expect(alert).toBeVisible()
  await expect
    .poll(async () => {
      const box = await alert.boundingBox()
      return box && box.y > 422 && box.x + box.width > 350
    })
    .toBe(true)
  await expect(dialog(page)).toHaveCount(0)
  expect(calls.map((c) => c.path)).toEqual(['/auth/me', '/roles'])
})

test('UI-02 角色列表在请求中显示加载标志，查询无记录后显示空列表，服务异常时提示原因', async ({
  page,
}) => {
  await setup(page)
  await page.goto('/roles')
  await expect(page.getByText('课程教师', { exact: true })).toBeVisible()
  let release!: () => void
  const pending = new Promise<void>((resolve) => {
    release = resolve
  })
  await page.route(
    '**/api/v1/roles?*',
    async (route) => {
      await pending
      await route.fulfill({ json: { items: [], page: 1, pageSize: 20, total: 0 } })
    },
    { times: 1 },
  )
  await page.getByPlaceholder('请输入角色名称').fill('查无此人')
  await button(page, '搜索').click()
  try {
    await expect(page.locator('.el-loading-mask')).toBeVisible()
  } finally {
    release()
  }
  await expect(page.locator('.el-loading-mask')).toBeHidden()
  await expect(page.getByText(/没有匹配的角色/)).toBeVisible()
  await expect(page.getByRole('alert')).toHaveCount(0)
  await page.route('**/api/v1/roles?*', (r) => r.fulfill({ status: 500 }))
  await button(page, '搜索').click()
  await expect(page.getByRole('alert')).toContainText('服务暂时不可用')
})

for (const [path, resource, hint] of [
  ['/organization', 'users', '搜索姓名或用户名'],
  ['/assignments', 'users', '搜索姓名或用户名'],
  ['/roles', 'roles', '请输入角色名称'],
  ['/constraints', 'constraints', '搜索约束名称'],
] as const) {
  test(`UI-03 ${path} 从第 2 页重新搜索时请求并显示第 1 页`, async ({ page }) => {
    await setup(page)
    const queries: URLSearchParams[] = []
    await page.route(`**/api/v1/${resource}?*`, (route) => {
      const query = new URL(route.request().url()).searchParams
      queries.push(query)
      // 搜索后仍保留两页，排除总页数变少造成分页控件自动回退。
      const index = Number(query.get('page'))
      const name = (query.get('keyword') ?? '原始') + index
      const common = { id: index, name, status: 'ACTIVE' }
      const row =
        resource === 'users'
          ? { ...common, username: 'user' + index, departmentId: 2, roleIds: [], phone: '1' }
          : resource === 'constraints'
            ? { ...common, targetType: 'UR', kind: 'MUTEX', memberIds: [3, 4] }
            : { ...common, description: '', parentRoleIds: [], permissionIds: [] }
      return route.fulfill({ json: { items: [row], page: index, pageSize: 1, total: 2 } })
    })
    await page.goto(path)
    await page.locator('.el-pagination .btn-next').click()
    await expect(page.getByText('原始2', { exact: true })).toBeVisible()
    const input = page.getByPlaceholder(hint)
    await input.fill('筛选')
    await input.press('Enter')
    await expect(page.getByText('筛选1', { exact: true })).toBeVisible()
    await expect(page.locator('.el-pager .is-active')).toHaveText('1')
    expect(queries.find((q) => q.has('keyword'))?.get('page')).toBe('1')
  })
}

test('ROL-02、ROL-03、COM-02 缺少应用查看权时保留直接权限，名称与说明各限制 24 和 48 字符', async ({
  page,
}) => {
  const { calls } = await setup(page, ['role:view', 'role:edit'])
  await page.goto('/roles')
  await button(page, '编辑').first().click()
  await expect(dialog(page).getByText(/没有读取应用目录的权限/)).toBeVisible()
  const name = page.locator('#role-name')
  const description = page.locator('#role-description')
  await name.fill('   ')
  await expect(button(page, '保存角色')).toBeDisabled()
  await name.fill('角'.repeat(25))
  await description.fill('说'.repeat(49))
  await expect(name).toHaveValue('角'.repeat(24))
  await expect(description).toHaveValue('说'.repeat(48))
  await button(page, '保存角色').click()
  await expect(dialog(page)).toHaveCount(0)
  expect(calls.some((c) => c.path.startsWith('/applications'))).toBe(false)
  expect(calls.find((c) => c.method === 'PUT')).toMatchObject({
    path: '/roles/3',
    body: {
      name: '角'.repeat(24),
      description: '说'.repeat(48),
      parentRoleIds: [4],
      permissionIds: [2],
    },
  })
})

test('ROL-05、ROL-06 移除唯一提供菜单的父角色时阻止提交，补选菜单后仅保存直接配置', async ({
  page,
}) => {
  const { calls } = await setup(page)
  await page.goto('/roles')
  await button(page, '编辑').first().click()
  await page.getByLabel('继承 教务成员').uncheck()
  await expect(dialog(page).getByText(/缺少所属菜单/)).toBeVisible()
  await expect(button(page, '保存角色')).toBeDisabled()
  const search = page.getByLabel('搜索当前应用的权限')
  await search.fill('COURSE:CREATE')
  await expect(page.getByLabel('直接配置 创建课程')).toBeChecked()
  await expect(page.getByLabel('直接配置 登录课程')).toHaveCount(0)
  await search.fill('课程管理')
  await page.getByLabel('直接配置 课程管理').check()
  await button(page, '保存角色').click()
  await expect(dialog(page)).toHaveCount(0)
  const saved = calls.find((c) => c.method === 'PUT')?.body as {
    parentRoleIds: number[]
    permissionIds: number[]
  }
  expect(saved.parentRoleIds).toEqual([])
  expect([...saved.permissionIds].sort()).toEqual([1, 2])
})

test('CST-02 缺少角色和应用查看权时两类规则均无可选成员，不能提交', async ({ page }) => {
  const { calls } = await setup(page, ['constraint:view', 'constraint:create'])
  await page.goto('/constraints')
  await button(page, '新增约束').click()
  await page.locator('#rule-name').fill('测试规则')
  for (const target of ['UR', 'RP']) {
    await page.locator('#rule-target').selectOption(target)
    await expect(
      dialog(page).getByText(target === 'UR' ? /暂无可选角色/ : /暂无可选权限/),
    ).toBeVisible()
    await expect(button(page, '保存约束')).toBeDisabled()
  }
  expect(calls.map((c) => c.path)).toEqual(['/auth/me', '/constraints'])
})

test('CST-05、COM-02 约束名称拒绝全空白，基数拒绝空值及小数，修正后提交整数上限', async ({
  page,
}) => {
  const { calls } = await setup(page)
  await page.goto('/constraints')
  await button(page, '新增约束').click()
  const name = page.locator('#rule-name')
  const limit = page.locator('#max-count')
  await page.getByRole('radio', { name: '选择角色 助教' }).check()
  await name.fill('  ')
  await button(page, '保存约束').click()
  await expect(name).toBeFocused()
  await name.fill('限'.repeat(25))
  await expect(name).toHaveValue('限'.repeat(24))
  for (const invalid of ['', '1.5']) {
    await limit.fill(invalid)
    await button(page, '保存约束').click()
    await expect(page.locator('#max-count:invalid')).toHaveCount(1)
  }
  expect(calls.every((c) => c.method === 'GET')).toBe(true)
  await limit.fill('1')
  await button(page, '保存约束').click()
  await expect(dialog(page)).toHaveCount(0)
  expect(calls.find((c) => c.method === 'POST')?.body).toMatchObject({
    name: '限'.repeat(24),
    memberId: 5,
    maxCount: 1,
  })
})

test('APP-01、API-01、UI-03 同时按关键字、方法和权限筛选接口，切换应用时清空筛选并隔离目录', async ({
  page,
}) => {
  await setup(page)
  await page.route('**/api/v1/applications', (r) =>
    r.fulfill({
      json: [
        { id: 7, code: 'courses', name: '课程系统', status: 'ACTIVE' },
        { id: 8, code: 'exams', name: '考试系统', status: 'DISABLED' },
      ],
    }),
  )
  const items = [
    {
      id: 1,
      applicationId: 7,
      operationId: 'listCourses',
      httpMethod: 'GET',
      path: '/courses',
      permissionIds: [1],
    },
    {
      id: 2,
      applicationId: 7,
      operationId: 'addCourse',
      httpMethod: 'POST',
      path: '/courses',
      permissionIds: [1],
    },
    {
      id: 3,
      applicationId: 7,
      operationId: 'getCourse',
      httpMethod: 'GET',
      path: '/courses/1',
      permissionIds: [],
    },
    {
      id: 4,
      applicationId: 7,
      operationId: 'listUsers',
      httpMethod: 'GET',
      path: '/users',
      permissionIds: [1],
    },
  ]
  await page.route('**/api/v1/applications/7/apis?*', (r) =>
    r.fulfill({ json: { items, total: items.length, page: 1, pageSize: 100 } }),
  )
  await page.route('**/api/v1/applications/8/permissions', (r) => r.fulfill({ json: [] }))
  await page.route('**/api/v1/applications/8/apis?*', (r) =>
    r.fulfill({
      json: {
        items: [
          {
            id: 5,
            applicationId: 8,
            operationId: 'exam',
            httpMethod: 'POST',
            path: '/exam',
            permissionIds: [],
          },
        ],
        total: 1,
        page: 1,
        pageSize: 100,
      },
    }),
  )
  await page.goto('/applications')
  await page.getByRole('tab', { name: /API 接口清单/ }).click()
  const search = page.getByLabel('搜索接口')
  const method = page.getByLabel('请求方法筛选')
  const permission = page.getByLabel('关联权限筛选')
  await search.fill('/COURSES')
  await method.selectOption('GET')
  await expect(page.getByText('getCourse', { exact: true })).toBeVisible()
  await permission.selectOption('1')
  await expect(page.locator('.el-table__row')).toHaveCount(1)
  await expect(page.getByText('listCourses', { exact: true })).toBeVisible()
  await button(page, '考试系统').click()
  await expect(page.getByText('exam', { exact: true })).toBeVisible()
  await expect(page.getByText('listCourses', { exact: true })).toHaveCount(0)
  await expect(search).toHaveValue('')
  await expect(method).toHaveValue('')
  await expect(permission).toHaveValue('0')
  await expect(permission.locator('option')).toHaveCount(1)
})

test('APP-04、UI-02 停用权限中心前提示全员登录风险，取消后不发送停用请求', async ({ page }) => {
  const { calls } = await setup(page)
  await page.route('**/api/v1/applications', (r) =>
    r.fulfill({
      json: [{ id: 7, code: 'permission-center', name: '权限管理系统', status: 'ACTIVE' }],
    }),
  )
  await page.goto('/applications')
  await button(page, '停用应用').click()
  const confirm = page.locator('.el-message-box')
  await expect(confirm).toContainText('所有用户都将无法登录权限管理系统，也无法在此恢复应用')
  await confirm.getByRole('button', { name: '取消' }).click()
  await expect(confirm).toBeHidden()
  await expect(button(page, '停用应用')).toBeVisible()
  expect(calls.every((c) => c.method === 'GET')).toBe(true)
})

test('COM-04、API-02 登记接口拒绝非法标识和含空白、查询或片段的路径，接受根路径', async ({
  page,
}) => {
  const { calls } = await setup(page)
  await page.goto('/applications')
  await page.getByRole('tab', { name: /API 接口清单/ }).click()
  await button(page, '登记接口').click()
  const operation = page.locator('#api-operation')
  const path = page.locator('#api-path')
  const save = button(page, '保存接口')
  await path.fill('/')
  for (const invalid of ['.', '..', 'a b', 'a/b']) {
    await operation.fill(invalid)
    await save.click()
    await expect(operation).toBeFocused()
  }
  await operation.fill('a'.repeat(129))
  await expect(operation).toHaveValue('a'.repeat(128))
  for (const invalid of ['courses', '/a b', '/a\tb', '/a?x', '/a#b']) {
    await path.fill(invalid)
    await save.click()
    await expect(path).toBeFocused()
  }
  expect(calls.every((c) => c.method === 'GET')).toBe(true)
  await path.fill('/')
  await save.click()
  await expect(dialog(page)).toHaveCount(0)
  expect(calls.find((c) => c.method === 'POST')?.body).toMatchObject({
    operationId: 'a'.repeat(128),
    path: '/',
    httpMethod: 'GET',
    permissionIds: [],
  })
})

test('OWN-02、OWN-03、COM-03 预览校验应用编码，区分登录资格和接口访问资格，保留原会话', async ({
  page,
}) => {
  const { calls } = await setup(page)
  const queries: URLSearchParams[] = []
  await page.route('**/api/v1/me/application-access?*', (r) => {
    const query = new URL(r.request().url()).searchParams
    queries.push(query)
    return r.fulfill({
      json: { loginAllowed: false, operationIds: query.has('operationId') ? [] : ['listCourses'] },
    })
  })
  await page.goto('/me')
  const app = page.locator('#app-code')
  const preview = button(page, '预览访问资格')
  await expect(page.locator('#applications option')).toHaveAttribute('value', 'courses')
  for (const invalid of ['', '1course', 'Course', 'course_test']) {
    await app.fill(invalid)
    await preview.click()
    await expect(app).toBeFocused()
  }
  expect(queries).toHaveLength(0)
  await app.fill('courses')
  await preview.click()
  const result = page.locator('.access-result')
  await expect(result).toContainText('不可登录')
  await expect(result.locator('code')).toHaveText('listCourses')
  await page.locator('#operation').fill('missing')
  await preview.click()
  await expect(result).toContainText('不可登录')
  await expect(result).toContainText('不可调用')
  expect(queries.map((q) => q.toString())).toEqual([
    'applicationCode=courses',
    'applicationCode=courses&operationId=missing',
  ])
  expect(calls.every((c) => c.method === 'GET')).toBe(true)
  expect(await page.evaluate(() => sessionStorage.getItem('rbac.access-token'))).toBe('session')
})

test('API-05 第二个接口登记失败时不提交权限，修正后仅重试第二个并复用首个接口', async ({
  page,
}) => {
  const { calls } = await setup(page)
  const registrations: unknown[] = []
  await page.route('**/api/v1/applications/7/apis', (route) => {
    const body = route.request().postDataJSON()
    registrations.push(body)
    // GET /courses 已被现有接口占用。第一次登记成功的接口不随第二次冲突而撤销。
    if (body.path === '/courses')
      return route.fulfill({ status: 409, json: { detail: '请求方法与路径已存在' } })
    const id = body.operationId === 'searchCourses' ? 10 : 11
    return route.fulfill({ status: 201, json: { id, applicationId: 7, ...body } })
  })
  await page.goto('/applications')
  await button(page, '新增权限').click()
  const form = dialog(page)
  await form.getByLabel('权限名称').fill('查阅课程')
  await form.getByPlaceholder('例如 course:delete').fill('course:read')
  const first = { operationId: 'searchCourses', httpMethod: 'GET', path: '/courses/search' }
  const second = { operationId: 'courseDetail', httpMethod: 'GET', path: '/courses' }
  for (const api of [first, second]) {
    await button(page, '添加接口').click()
    await form.getByLabel('接口标识（operationId）').last().fill(api.operationId)
    await form.getByLabel('请求路径').last().fill(api.path)
  }
  await button(page, '保存权限').click()
  await expect(form.getByRole('alert')).toContainText('请求方法与路径已存在')
  expect(registrations).toEqual([
    { ...first, permissionIds: [] },
    { ...second, permissionIds: [] },
  ])
  expect(calls.every((c) => c.method === 'GET')).toBe(true)
  await expect(form.getByLabel('接口标识（operationId）')).toHaveValue(second.operationId)
  const saved = form.locator('.authorization-line').filter({ hasText: first.operationId })
  await saved.getByRole('button', { name: '移除' }).click()
  await form.getByLabel('选择已登记的接口').selectOption('10')
  await button(page, '关联已有接口').click()
  await expect(saved).toBeVisible()
  await form.getByLabel('请求路径').fill('/courses/{id}')
  await button(page, '保存权限').click()
  await expect(form).toHaveCount(0)
  expect(registrations).toHaveLength(3)
  expect(registrations[2]).toEqual({ ...second, path: '/courses/{id}', permissionIds: [] })
  expect(calls.filter((c) => c.method === 'POST')).toMatchObject([
    { path: '/applications/7/permissions', body: { code: 'course:read', apiIds: [10, 11] } },
  ])
})
