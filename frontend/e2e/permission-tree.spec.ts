import { expect, test } from '@playwright/test'
import { button, dialog, setup } from './fixtures'

test('ROL-06 编辑角色时勾选按钮补选菜单，取消未继承的菜单时移除按钮', async ({ page }) => {
  await setup(page)
  await page.goto('/roles')
  await button(page, '编辑').first().click()
  const menu = dialog(page).getByLabel('直接配置 课程管理')
  const create = dialog(page).getByLabel('直接配置 创建课程')
  await expect(create).toBeChecked()
  await expect(menu).not.toBeChecked()
  await create.uncheck()
  await dialog(page).getByLabel('继承 教务成员').uncheck()
  await dialog(page).getByLabel('搜索当前应用的权限').fill('创建')
  await create.check()
  await expect(menu).toBeChecked()
  await menu.uncheck()
  await expect(create).not.toBeChecked()
})

test('CST-02 可跨应用选择、检索和移除互斥权限，选按钮不自动选菜单', async ({ page }) => {
  const { calls } = await setup(page)
  await page.route('**/api/v1/applications', (route) =>
    route.fulfill({
      json: [
        { id: 7, name: '课程系统', code: 'courses', status: 'ACTIVE' },
        { id: 8, name: '考试系统', code: 'exams', status: 'ACTIVE' },
      ],
    }),
  )
  await page.route('**/api/v1/applications/8/permissions', (route) =>
    route.fulfill({
      json: [
        {
          id: 11,
          name: '发布考试',
          code: 'exam:publish',
          applicationId: 8,
          type: 'BUTTON',
          parentId: null,
          status: 'ACTIVE',
          apiIds: [],
        },
      ],
    }),
  )
  await page.goto('/constraints')
  await button(page, '新增约束').click()
  const form = dialog(page)
  await form.getByLabel('约束名称').fill('课程与考试互斥')
  await form.getByLabel('适用关系').selectOption('RP')
  await form.getByLabel('约束类型').selectOption('MUTEX')
  const search = form.getByLabel('搜索当前应用的权限')
  const create = form.getByRole('checkbox', { name: '选择权限 创建课程' })
  await button(page, '收起课程管理').click()
  await expect(create).toBeHidden()
  await search.fill('course:create')
  await expect(form.getByLabel('选择权限 登录课程')).toBeHidden()
  await create.check()
  await expect(form.getByLabel('选择权限 课程管理')).not.toBeChecked()
  await search.fill('登录')
  await form.getByLabel('选择权限 登录课程').check()
  await button(page, '考试系统').click()
  await expect(search).toHaveValue('')
  await form.getByLabel('选择权限 发布考试').check()
  await button(page, '移除 课程系统 / 登录课程').click()
  await button(page, '课程系统').click()
  await expect(create).toBeChecked()
  await expect(form.getByLabel('选择权限 登录课程')).not.toBeChecked()
  await button(page, '保存约束').click()
  await expect(form).toHaveCount(0)
  expect(calls.find((c) => c.method === 'POST')?.body).toEqual({
    name: '课程与考试互斥',
    targetType: 'RP',
    kind: 'MUTEX',
    memberIds: [2, 11],
  })
})

test('CST-06 窄屏下共现权限共用一棵树，依赖项不能作为自身前置项', async ({ page }) => {
  const { calls } = await setup(page)
  await page.setViewportSize({ width: 390, height: 650 })
  await page.goto('/constraints')
  await button(page, '新增约束').click()
  const form = dialog(page)
  await form.getByLabel('约束名称').fill('创建课程前须登录')
  await form.getByLabel('适用关系').selectOption('RP')
  await form.getByLabel('约束类型').selectOption('COOCCURRENCE')
  await form.getByRole('radio', { name: '选择权限 创建课程' }).check()
  await form.getByRole('button', { name: /前置项/ }).click()
  await expect(form.getByLabel('搜索当前应用的权限')).toHaveCount(1)
  await expect(form.getByRole('checkbox', { name: '选择权限 创建课程' })).toBeDisabled()
  const body = form.locator('.el-dialog__body')
  await body.evaluate((node) => {
    node.scrollTop = node.scrollHeight
  })
  await button(page, '保存约束').click()
  await expect(form.getByRole('alert')).toContainText('请至少选择一项前置项')
  await expect(form.getByRole('alert')).toBeInViewport({ ratio: 1 })
  expect(calls.some((c) => c.method === 'POST')).toBe(false)
  await form.getByRole('checkbox', { name: '选择权限 登录课程' }).check()
  expect(await body.evaluate((node) => node.scrollWidth <= node.clientWidth)).toBe(true)
  await button(page, '保存约束').click()
  await expect(form).toHaveCount(0)
  expect(calls.find((c) => c.method === 'POST')?.body).toEqual({
    name: '创建课程前须登录',
    targetType: 'RP',
    kind: 'COOCCURRENCE',
    dependentId: 2,
    requiredIds: [3],
  })
})
