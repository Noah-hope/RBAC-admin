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
