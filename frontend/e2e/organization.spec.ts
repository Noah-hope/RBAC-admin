import { test, expect } from '@playwright/test'
import { setup, button, dialog } from './fixtures'
test('USR-05、USR-03 限制可选部门，手机号必填，不提交密码占位符', async ({ page }) => {
  const { calls } = await setup(page)
  await page.goto('/organization')
  await expect(page.getByText('教务处及下级部门')).toBeVisible()
  await button(page, '编辑').first().click()
  const password = page.getByLabel('密码', { exact: true })
  await expect(password).toHaveAttribute('type', 'password')
  await expect(password).toHaveAttribute('placeholder', '••••••••')
  await expect(password).toHaveValue('')
  await expect(page.locator('#user-department option')).toHaveCount(2)
  await page.locator('#user-phone').fill('')
  await button(page, '保存用户').click()
  await expect(page.locator('#user-phone:invalid')).toHaveCount(1)
  await page.locator('#user-phone').fill('13000000009')
  await page.locator('#user-department').selectOption('3')
  await button(page, '保存用户').click()
  await expect(dialog(page)).toHaveCount(0)
  expect(calls.find((c) => c.method === 'PUT')?.body).toEqual({
    departmentId: 3,
    name: '林晓',
    username: 'lin',
    phone: '13000000009',
  })
})
test('USR-05 密码与用户资料一起保存，保留密码首尾空格', async ({ page }) => {
  const { calls } = await setup(page)
  await page.goto('/organization')
  await button(page, '编辑').last().click()
  await page.getByLabel('姓名', { exact: true }).fill('赵明远')
  await page.getByLabel('密码', { exact: true }).fill(' sample password ')
  await button(page, '保存用户').click()
  await expect(dialog(page)).toHaveCount(0)
  expect(calls.filter((c) => c.method !== 'GET')).toMatchObject([
    {
      method: 'PUT',
      path: '/users/9',
      body: {
        username: 'zhao',
        name: '赵明远',
        phone: '13000000002',
        departmentId: 3,
        password: ' sample password ',
      },
    },
  ])
})
test('USR-05 取消编辑不把密码带给其他用户，输入后清空也不提交密码', async ({ page }) => {
  const { calls } = await setup(page)
  await page.goto('/organization')
  const password = page.getByLabel('密码', { exact: true })
  await button(page, '编辑').first().click()
  await password.fill('discarded')
  await button(page, '取消').click()
  await expect(dialog(page)).toHaveCount(0)
  await button(page, '编辑').last().click()
  await expect(password).toHaveValue('')
  await password.fill('temporary')
  await password.clear()
  await button(page, '保存用户').click()
  await expect(dialog(page)).toHaveCount(0)
  expect(calls.filter((c) => c.method === 'PUT').map((c) => c.body)).toEqual([
    { username: 'zhao', name: '赵明', phone: '13000000002', departmentId: 3 },
  ])
})
test('USR-04 新增用户仍须填写初始密码', async ({ page }) => {
  const { calls } = await setup(page)
  await page.goto('/organization')
  await button(page, '新增用户').click()
  await page.getByLabel('姓名', { exact: true }).fill('王莉')
  await page.getByLabel('用户名', { exact: true }).fill('wang')
  await page.getByLabel('手机号', { exact: true }).fill('13000000003')
  const password = page.getByLabel('初始密码')
  await button(page, '保存用户').click()
  await expect(password).toBeFocused()
  await password.fill('initial')
  await button(page, '保存用户').click()
  await expect(dialog(page)).toHaveCount(0)
  expect(calls.find((c) => c.method === 'POST')?.body).toEqual({
    username: 'wang',
    name: '王莉',
    phone: '13000000003',
    departmentId: 2,
    initialPassword: 'initial',
  })
})
test('USR-02、ORG-03 可筛选直属或下级用户，上级部门排除自身和后代', async ({ page }) => {
  const { calls } = await setup(page)
  await page.goto('/organization')
  await page.getByRole('tree').getByText('教务处', { exact: true }).click()
  await expect.poll(() => calls.at(-1)?.query.get('includeChildren')).toEqual('false')
  await page.getByLabel('包含下级部门').check()
  await expect.poll(() => calls.at(-1)?.query.get('includeChildren')).toEqual('true')
  expect(calls.at(-1)?.query.get('departmentId')).toBe('2')
  await button(page, '编辑部门').click()
  await expect(page.locator('#department-parent option')).toHaveText(['根部门'])
  await page.locator('#department-name').fill('教学部')
  await button(page, '保存部门').click()
  await expect(dialog(page)).toHaveCount(0)
  expect(calls.find((c) => c.method === 'PUT')).toMatchObject({
    path: '/departments/2',
    body: { name: '教学部', parentId: 1 },
  })
})
test('UI-05 无部门操作权限时保留按钮，点击删除只提示无权', async ({ page }) => {
  const { calls } = await setup(page, ['user:view'])
  await page.goto('/organization')
  await expect(button(page, '新增部门')).toBeVisible()
  await page.getByRole('tree').getByText('教务处', { exact: true }).click()
  await expect(button(page, '编辑部门')).toBeVisible()
  await button(page, '删除部门').click()
  await expect(page.getByText('当前账号没有此操作权限')).toBeVisible()
  await expect(page.locator('.el-message-box')).toHaveCount(0)
  expect(calls.every((c) => c.method === 'GET')).toBe(true)
})
test('ORG-04、UI-02 根部门无删除按钮，删除非根部门须确认', async ({ page }) => {
  const { calls } = await setup(page, ['user:view', 'department:delete'])
  await page.goto('/organization')
  await page.getByRole('tree').getByText('根部门', { exact: true }).click()
  await expect(button(page, '删除部门')).toHaveCount(0)
  await page.getByRole('tree').getByText('教研组', { exact: true }).click()
  await button(page, '删除部门').click()
  await page.locator('.el-message-box__btns .el-button--primary').click()
  await expect.poll(() => calls.find((c) => c.method === 'DELETE')?.path).toEqual('/departments/3')
})
test('ASN-01、UI-05 缺少分配权时单人和批量操作仅提示无权，不发请求', async ({ page }) => {
  const { calls } = await setup(page, ['assignment:view', 'user:view', 'role:view'])
  await page.goto('/assignments')
  await expect(button(page, '分配角色').first()).toBeVisible()
  const count = calls.length
  await button(page, '批量分配').click()
  await expect(page.getByText('当前账号没有此操作权限')).toBeVisible()
  await button(page, '批量撤销').click()
  await button(page, '分配角色').first().click()
  await expect(dialog(page)).toHaveCount(0)
  expect(calls).toHaveLength(count)
})
test('ASN-01 无角色查看权时不加载角色目录，点击授权按钮提示无权', async ({ page }) => {
  const { calls } = await setup(page, [
    'assignment:view',
    'user:view',
    'assignment:edit',
    'assignment:batch',
  ])
  await page.goto('/assignments')
  await button(page, '分配角色').first().click()
  await expect(page.getByText('当前账号没有此操作权限')).toBeVisible()
  await button(page, '批量分配').click()
  await expect(dialog(page)).toHaveCount(0)
  expect(calls.map((c) => c.path)).toEqual(['/auth/me', '/departments', '/users'])
})
test('ASN-02、UI-02 撤销全部直接角色须确认，确认后提交空集合', async ({ page }) => {
  const { calls } = await setup(page)
  await page.goto('/assignments')
  await button(page, '分配角色').first().click()
  await page.getByLabel('选择角色 课程教师').uncheck()
  await page.getByLabel('选择角色 助教').uncheck()
  await button(page, '保存分配').click()
  await page.locator('.el-message-box__btns .el-button--primary').click()
  await expect(dialog(page)).toHaveCount(0)
  expect(calls.find((c) => c.method === 'PUT')).toMatchObject({
    path: '/users/8/roles',
    body: { roleIds: [] },
  })
})
for (const [label, action] of [
  ['批量分配', 'GRANT'],
  ['批量撤销', 'REVOKE'],
] as const) {
  test(`ASN-04、UI-05 ${label}未选用户时禁用，勾选后提交用户、角色和操作`, async ({ page }) => {
    const { calls } = await setup(page)
    await page.goto('/assignments')
    await expect(button(page, label)).toBeDisabled()
    await page.locator('.el-table__row .el-checkbox').first().click()
    await button(page, label).click()
    await page.getByLabel('选择角色 助教').check()
    await button(page, '保存分配').click()
    await expect(dialog(page)).toHaveCount(0)
    expect(calls.find((c) => c.method === 'POST')).toMatchObject({
      path: '/user-role-assignments',
      body: { userIds: [8], roleIds: [5], action },
    })
  })
}
test('ASN-01 仅有授权查看权时按用户编号查询，不加载用户和角色目录', async ({ page }) => {
  const { calls } = await setup(page, ['assignment:view'])
  await page.goto('/assignments')
  await page.getByLabel('用户 ID').fill('8')
  await button(page, '查询授权').click()
  await expect(dialog(page).locator('.grant-source')).toHaveCount(2)
  expect(calls.map((c) => c.path)).toEqual(['/auth/me', '/users/8/authorization'])
})

for (const action of ['停用', '删除']) {
  test(`USR-08 ${action}前仅对本人提示登录影响，取消后不改变账号`, async ({ page }) => {
    const { calls } = await setup(page)
    await page.goto('/organization')
    const confirm = page.locator('.el-message-box')
    for (const name of ['林晓', '赵明']) {
      const row = page.getByRole('row').filter({ hasText: name })
      await row.getByRole('button', { name: action }).click()
      const warning = name === '林晓' ? '这将影响当前登录账号。' : ''
      await expect(
        confirm.getByText(`确定${action}「${name}」？${warning}`, { exact: true }),
      ).toBeVisible()
      await confirm.getByRole('button', { name: '取消' }).click()
      await expect(confirm).toBeHidden()
      await expect(row.getByText('正常')).toBeVisible()
      expect(calls.every((c) => c.method === 'GET')).toBe(true)
    }
  })
}
