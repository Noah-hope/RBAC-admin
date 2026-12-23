import { expect, test, type Page } from '@playwright/test'
import type { ConstraintViolation } from '../src/api/types'
import { button, dialog, setup } from './fixtures'

async function rejectWrite(page: Page, path: string, violations: ConstraintViolation[]) {
  const detail = path.startsWith('constraints') ? '约束设置失败' : '授权违反约束'
  await page.route('**/api/v1/' + path, (route) => {
    if (route.request().method() === 'GET') return route.fallback()
    return route.fulfill({
      status: 409,
      json: { code: 'CONSTRAINT_VIOLATION', detail, violations },
    })
  })
}

test('CST-03 新增基数约束显示同名占用者和范围外人数，修改后可重试', async ({ page }) => {
  await setup(page)
  await rejectWrite(page, 'constraints', [
    {
      ruleId: 6,
      ruleName: '教师名额',
      reason: '角色「课程教师」最多允许 3 人持有，已有 4 人持有。',
      conflicts: {
        targetType: 'UR',
        count: 4,
        holders: [
          { id: 8, name: '张敏' },
          { id: 9, name: '张敏' },
        ],
      },
    },
  ])
  await page.goto('/constraints')
  await button(page, '新增约束').click()
  await page.locator('#rule-name').fill('教师名额')
  await dialog(page).getByLabel('搜索角色').fill('教师')
  await expect(dialog(page).getByLabel('选择角色 助教')).toHaveCount(0)
  await dialog(page).getByRole('radio', { name: '选择角色 课程教师' }).check()
  await page.locator('#max-count').fill('3')
  await button(page, '保存约束').click()
  const alert = dialog(page).getByRole('alert')
  await expect(alert).toContainText('教师名额')
  await expect(alert).toContainText('角色「课程教师」最多允许 3 人持有，已有 4 人持有。')
  await expect(alert).toContainText('涉及 4 名用户')
  await expect(alert).toContainText('2 名用户在管理范围外')
  await expect(alert.getByRole('listitem')).toHaveText(['张敏 #8', '张敏 #9'])
  await expect(page.locator('#max-count')).toHaveValue('3')
  await expect(dialog(page).getByLabel('选择角色 课程教师')).toBeChecked()
  await page.unroute('**/api/v1/constraints')
  await page.locator('#max-count').fill('4')
  await button(page, '保存约束').click()
  await expect(dialog(page)).toHaveCount(0)
})

test('CST-03 编辑 RP 规则逐条显示原因及角色，长名单可滚动，切换类型清除错误', async ({ page }) => {
  await setup(page)
  const holders = Array.from({ length: 36 }, (_, i) => ({ id: i + 1, name: '课程负责人' + i }))
  await rejectWrite(page, 'constraints/1', [
    {
      ruleId: 1,
      ruleName: '课程可见范围',
      reason: '配置该权限的角色过多',
      conflicts: { targetType: 'RP', count: 36, holders },
    },
    { ruleId: 2, ruleName: '课程审核', reason: '缺少前置权限' },
  ])
  await page.goto('/constraints')
  await button(page, '编辑').first().click()
  await page.locator('#rule-name').fill('课程可见范围')
  await dialog(page).getByLabel('适用关系').selectOption('RP')
  await dialog(page).getByRole('radio', { name: '选择权限 课程管理' }).check()
  await button(page, '保存约束').click()
  const alert = dialog(page).getByRole('alert')
  await expect(alert).toContainText(/课程可见范围.*配置该权限的角色过多/)
  await expect(alert).toContainText(/课程审核.*缺少前置权限/)
  await expect(alert).toContainText('涉及 36 个角色')
  await expect(alert).not.toContainText('未显示')
  const list = alert.getByRole('list')
  await expect(list.getByRole('listitem')).toHaveCount(36)
  expect(await list.evaluate((node) => node.scrollHeight > node.clientHeight)).toBe(true)
  await list.getByText('课程负责人35 #36').scrollIntoViewIfNeeded()
  await expect(list.getByText('课程负责人35 #36')).toBeInViewport()
  await dialog(page).getByLabel('约束类型').selectOption('MUTEX')
  await expect(alert).toHaveCount(0)
})

test('CST-03 启用规则时冲突用户均在范围外，只显示总数和范围外人数', async ({ page }) => {
  await setup(page)
  await rejectWrite(page, 'constraints/2/status', [
    {
      ruleId: 2,
      ruleName: '教务岗位',
      reason: '同时拥有互斥角色',
      conflicts: { targetType: 'UR', count: 3, holders: [] },
    },
  ])
  await page.goto('/constraints')
  await button(page, '启用').click()
  await page.locator('.el-message-box__btns .el-button--primary').click()
  const alert = page.getByRole('alert')
  await expect(alert).toContainText(/教务岗位.*同时拥有互斥角色/)
  await expect(alert).toContainText('涉及 3 名用户')
  await expect(alert).toContainText('3 名用户在管理范围外')
  await expect(alert.getByRole('list')).toHaveCount(0)
  await expect(button(page, '启用')).toBeEnabled()
})

for (const batch of [false, true]) {
  test(
    'CST-10 ' + (batch ? '批量分配' : '单人分配') + '角色时仅提示规则名和原因，保留选择',
    async ({ page }) => {
      await setup(page)
      await rejectWrite(page, batch ? 'user-role-assignments' : 'users/8/roles', [
        { ruleId: 2, ruleName: '教务岗位', reason: '同时拥有互斥角色' },
      ])
      await page.goto('/assignments')
      if (batch) await page.locator('.el-table__row .el-checkbox').first().click()
      await button(page, batch ? '批量分配' : '分配角色')
        .first()
        .click()
      const role = page.getByLabel('选择角色 教务成员')
      await role.check()
      await button(page, '保存分配').click()
      const alert = dialog(page).getByRole('alert')
      await expect(alert).toHaveText('授权违反约束 「教务岗位」同时拥有互斥角色')
      await expect(role).toBeChecked()
    },
  )
}
