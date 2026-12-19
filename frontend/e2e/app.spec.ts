import { test, expect } from '@playwright/test'
import { setup, button, dialog } from './fixtures'

test('使用权限中心登录并恢复身份，退出时撤销会话', async ({ page }) => {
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
test('登录失败显示后端提示', async ({ page }) => {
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
test('普通用户只查本人授权及访问资格，不加载管理数据', async ({ page }) => {
  const { calls } = await setup(page, ['application:login'])
  await page.goto('/me')
  await expect(page.locator('nav a')).toHaveCount(1)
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
  await page.goto('/roles')
  await expect(page.getByText('暂时无法访问')).toBeVisible()
  expect(calls.every((c) => c.path === '/auth/me' || c.path.startsWith('/me/'))).toBeTruthy()
})
test('只读权限看得到接口和菜单下的按钮，隐藏写操作', async ({ page }) => {
  await setup(page, ['application:view'])
  await page.goto('/applications')
  await button(page, '收起课程管理').click()
  await expect(page.getByText('创建课程')).toHaveCount(0)
  await expect(page.getByText('登录课程')).toBeVisible()
  await expect(button(page, '新增应用')).toHaveCount(0)
  await page.getByRole('tab', { name: /API 接口清单/ }).click()
  await expect(page.getByText('listCourses')).toBeVisible()
  await expect(button(page, '登记接口')).toHaveCount(0)
})
test('编辑应用只提交名称，状态变更使用独立操作', async ({ page }) => {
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
test('可新增独立按钮并关联已登记接口', async ({ page }) => {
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
test('接口编辑提交完整权限集合，解除关联前禁用删除', async ({ page }) => {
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
test('角色允许直接和继承同时存在，保存失败保留选择及约束原因', async ({ page }) => {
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
test('角色详情按来源显示路径和接口', async ({ page }) => {
  await setup(page)
  await page.goto('/roles')
  await button(page, '详情').first().click()
  await expect(dialog(page).getByText(/课程教师 → 教务成员/)).toBeVisible()
  await dialog(page).locator('summary').click()
  await expect(dialog(page).getByText('listCourses')).toBeVisible()
})
test('基数总数独立于可见名单，启用中的规则不能直接删除', async ({ page }) => {
  await setup(page)
  await page.goto('/constraints')
  await expect(button(page, '删除').first()).toBeDisabled()
  await button(page, '详情').first().click()
  await expect(dialog(page).getByText(/已占用 2/)).toBeVisible()
  await expect(dialog(page).getByText(/范围外/)).toBeVisible()
})
test('同一共现约束可选择两个前置项', async ({ page }) => {
  const { calls } = await setup(page)
  await page.goto('/constraints')
  await button(page, '新增约束').click()
  await page.locator('#rule-name').fill('教师前提')
  await dialog(page).getByLabel('约束类型').selectOption('COOCCURRENCE')
  await page.locator('#dependent').selectOption('3')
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
  test('六个页面可导航且无页面横向溢出 ' + width, async ({ page }) => {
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
