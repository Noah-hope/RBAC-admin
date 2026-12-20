import { test, expect } from '@playwright/test'
import { setup, button, dialog } from './fixtures'
test('用户编辑限制管理范围，必填电话并且不附带初始密码或状态', async ({ page }) => {
  const { calls } = await setup(page)
  await page.goto('/organization')
  await expect(page.getByText('教务处及下级部门')).toBeVisible()
  await button(page, '编辑').first().click()
  await expect(page.locator('#user-password')).toHaveCount(0)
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
test('部门树支持直属和下级筛选，修改上级禁止选自身或后代', async ({ page }) => {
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
test('没有部门操作权限仍显示操作栏，选择非根部门后点击删除只提示无权', async ({ page }) => {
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
test('删除非根部门通过独立的删除权限和确认框', async ({ page }) => {
  const { calls } = await setup(page, ['user:view', 'department:delete'])
  await page.goto('/organization')
  await page.getByRole('tree').getByText('根部门', { exact: true }).click()
  await expect(button(page, '删除部门')).toHaveCount(0)
  await page.getByRole('tree').getByText('教研组', { exact: true }).click()
  await button(page, '删除部门').click()
  await page.locator('.el-message-box__btns .el-button--primary').click()
  await expect.poll(() => calls.find((c) => c.method === 'DELETE')?.path).toEqual('/departments/3')
})
test('可以查看用户和角色但没有分配权，点击批量操作和单人分配均不发请求', async ({ page }) => {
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
test('缺少角色查看权时不加载角色目录，授权按钮仍能提示无权', async ({ page }) => {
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
test('删除全部直接角色需要确认并提交空集合', async ({ page }) => {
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
  test(label + '提交用户、角色和操作', async ({ page }) => {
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
test('只有授权查看权限时允许通过 ID 查询，不加载无权访问的目录', async ({ page }) => {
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
