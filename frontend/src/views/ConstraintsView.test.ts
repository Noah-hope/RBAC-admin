import { flushPromises, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { useSession } from '../stores/session'
import ConstraintsView from './ConstraintsView.vue'
const rule = {
  id: 5,
  name: '教学资格',
  kind: 'COOCCURRENCE',
  targetType: 'UR',
  status: 'ACTIVE',
  dependentId: 22,
  requiredIds: [11],
}
const write = vi.fn()
let view: ReturnType<typeof mount>
beforeEach(async () => {
  write.mockReset()
  const pinia = createPinia()
  setActivePinia(pinia)
  useSession().user = {
    subject: '1',
    roles: [],
    permissions: ['role:view', 'application:view', 'constraint:create', 'constraint:edit'],
    no: 'teacher',
    name: '教师',
  }
  vi.stubGlobal('fetch', async (path: string, init: RequestInit) => {
    const url = new URL(path, 'http://localhost')
    if (init.method === 'POST' || init.method === 'PUT') {
      write(init.method, url.pathname, JSON.parse(init.body as string))
      return Response.json(rule)
    }
    switch (url.pathname) {
      case '/api/v1/constraints':
        return Response.json({ items: [rule], total: 1, page: 1, pageSize: 20 })
      case '/api/v1/constraints/5':
        return Response.json(rule)
      case '/api/v1/roles':
        return Response.json({
          items: [
            { id: 22, name: '教师' },
            { id: 11, name: '成员' },
            { id: 12, name: '助教' },
          ],
          page: 1,
          pageSize: 100,
          total: 3,
        })
      case '/api/v1/applications':
        return Response.json([
          { id: 1, name: '教务' },
          { id: 2, name: '选课' },
        ])
      case '/api/v1/applications/1/permissions':
        return Response.json([
          { id: 31, name: '课程', code: 'course:view', parentId: null, type: 'MENU' },
          { id: 32, name: '学期', code: 'term:view', parentId: null, type: 'MENU' },
          { id: 33, name: '新增课程', code: 'course:add', parentId: 31, type: 'BUTTON' },
        ])
      case '/api/v1/applications/2/permissions':
        return Response.json([
          { id: 41, name: '课程', code: 'choose:view', parentId: null, type: 'MENU' },
        ])
      default:
        throw new Error(path)
    }
  })
  view = mount(ConstraintsView, {
    attachTo: document.body,
    global: { plugins: [pinia, ElementPlus] },
  })
  await flushPromises()
})
afterEach(() => {
  view.unmount()
  document.body.replaceChildren()
  vi.unstubAllGlobals()
})
async function click(name: string) {
  const button = Array.from(document.querySelectorAll('button')).find(
    (b) => b.textContent?.trim() === name,
  )
  expect(button).toBeDefined()
  button!.click()
  await flushPromises()
}
async function select(input: string, value: string) {
  const element = document.querySelector<HTMLInputElement | HTMLSelectElement>(
    '#constraint-form ' + input,
  )!
  element.value = value
  element.dispatchEvent(
    new Event(element.tagName === 'SELECT' ? 'change' : 'input', { bubbles: true }),
  )
  await flushPromises()
}
function choice(label: string) {
  const input = document.querySelector<HTMLInputElement>(
    `#constraint-form input[aria-label="选择${label}"]`,
  )
  expect(input, label).toBeTruthy()
  return input!
}
async function press(label: string) {
  const button = document.querySelector<HTMLButtonElement>(
    `#constraint-form button[aria-label="${label}"]`,
  )
  expect(button, label).toBeTruthy()
  button!.click()
  await flushPromises()
}
it('CST-01、CST-02 编辑共现规则时区分依赖项和前置项，保留多个前置项', async () => {
  expect(view.text()).toContain('教师 需要 成员')
  await click('编辑')
  expect(choice('角色 教师').checked).toBe(true)
  await press('前置项')
  expect(choice('角色 教师').disabled).toBe(true)
  expect(choice('角色 成员').checked).toBe(true)
  choice('角色 助教').click()
  await flushPromises()
  await click('保存约束')
  expect(write).toHaveBeenCalledWith('PUT', '/api/v1/constraints/5', {
    name: '教学资格',
    kind: 'COOCCURRENCE',
    targetType: 'UR',
    dependentId: 22,
    requiredIds: [11, 12],
  })
})
it('CST-06 权限共现排除自身，提交一个依赖项和两个前置项', async () => {
  await click('新增约束')
  await select('#rule-name', '新增课程的前提')
  await select('#rule-target', 'RP')
  await select('#rule-kind', 'COOCCURRENCE')
  expect(choice('权限 新增课程').type).toBe('radio')
  choice('权限 新增课程').click()
  await press('前置项')
  expect(choice('权限 新增课程').disabled).toBe(true)
  expect(choice('权限 课程').checked).toBe(false)
  choice('权限 课程').click()
  await flushPromises()
  choice('权限 学期').click()
  await flushPromises()
  await click('保存约束')
  expect(write).toHaveBeenCalledWith('POST', '/api/v1/constraints', {
    name: '新增课程的前提',
    targetType: 'RP',
    kind: 'COOCCURRENCE',
    dependentId: 33,
    requiredIds: [31, 32],
  })
})
it('CST-05 允许将角色人数上限设为零', async () => {
  await click('新增约束')
  await select('#rule-name', '冻结授权')
  await select('[aria-label="搜索角色"]', '成员')
  expect(document.querySelectorAll('#constraint-form input[type=radio]')).toHaveLength(1)
  choice('角色 成员').click()
  await select('#max-count', '0')
  await click('保存约束')
  expect(write).toHaveBeenCalledWith('POST', '/api/v1/constraints', {
    name: '冻结授权',
    targetType: 'UR',
    kind: 'CARDINALITY',
    memberId: 11,
    maxCount: 0,
  })
})
it('CST-02、CST-06 互斥至少选两项，切换类型后不提交旧字段', async () => {
  await click('编辑')
  await select('#rule-kind', 'MUTEX')
  const choices = document.querySelectorAll<HTMLInputElement>(
    '#constraint-form input[type=checkbox]',
  )
  choices[0]!.click()
  await click('保存约束')
  expect(write).not.toHaveBeenCalled()
  expect(document.body.textContent).toContain('互斥组至少选择两项')
  choices[1]!.click()
  await flushPromises()
  expect(document.body.textContent).not.toContain('互斥组至少选择两项')
  await click('保存约束')
  expect(write).toHaveBeenCalledWith('PUT', '/api/v1/constraints/5', {
    name: '教学资格',
    targetType: 'UR',
    kind: 'MUTEX',
    memberIds: [22, 11],
  })
})
it('CST-02 按标识搜索保留父菜单，跨应用选互斥权限时不自动选菜单', async () => {
  await click('新增约束')
  await select('#rule-name', '跨系统互斥')
  await select('#rule-target', 'RP')
  await select('#rule-kind', 'MUTEX')
  await press('收起课程')
  await select('input[type=search]', 'COURSE:ADD')
  expect(choice('权限 课程').checked).toBe(false)
  choice('权限 新增课程').click()
  await flushPromises()
  expect(choice('权限 课程').checked).toBe(false)
  await press('选课')
  choice('权限 课程').click()
  await flushPromises()
  expect(document.body.textContent).toContain('教务 / 新增课程')
  expect(document.body.textContent).toContain('选课 / 课程')
  await click('保存约束')
  expect(write).toHaveBeenCalledWith('POST', '/api/v1/constraints', {
    name: '跨系统互斥',
    targetType: 'RP',
    kind: 'MUTEX',
    memberIds: [33, 41],
  })
})
it('CST-02、CST-06 更换依赖项时移除相同的前置项，切换适用关系清空成员', async () => {
  await click('编辑')
  choice('角色 成员').click()
  await press('前置项')
  expect(choice('角色 成员').disabled).toBe(true)
  expect(choice('角色 成员').checked).toBe(false)
  await click('保存约束')
  expect(write).not.toHaveBeenCalled()
  choice('角色 教师').click()
  await select('#rule-target', 'RP')
  expect(document.querySelectorAll('#constraint-form input:checked')).toHaveLength(0)
  expect(choice('权限 课程').type).toBe('radio')
  await click('保存约束')
  expect(write).not.toHaveBeenCalled()
})
it('CST-02、CST-05 未选受限角色时不提交基数规则，选择后仅提交该角色', async () => {
  await click('新增约束')
  await select('#rule-name', '助教人数')
  await click('保存约束')
  expect(write).not.toHaveBeenCalled()
  expect(document.body.textContent).toContain('请选择受限角色')
  choice('角色 教师').click()
  await flushPromises()
  choice('角色 助教').click()
  await flushPromises()
  await click('保存约束')
  expect(write).toHaveBeenCalledTimes(1)
  expect(write).toHaveBeenCalledWith('POST', '/api/v1/constraints', {
    name: '助教人数',
    targetType: 'UR',
    kind: 'CARDINALITY',
    memberId: 12,
    maxCount: 1,
  })
})
it('CST-06、UI-02 共现缺少依赖项或前置项时显示不同原因，补齐后才提交', async () => {
  await click('新增约束')
  await select('#rule-name', '教师须为成员')
  await select('#rule-kind', 'COOCCURRENCE')
  await click('保存约束')
  expect(document.body.textContent).toContain('请选择依赖项')
  expect(write).not.toHaveBeenCalled()
  choice('角色 教师').click()
  await flushPromises()
  await click('保存约束')
  expect(document.body.textContent).toContain('请至少选择一项前置项')
  expect(write).not.toHaveBeenCalled()
  await press('前置项')
  choice('角色 成员').click()
  await flushPromises()
  await click('保存约束')
  expect(write).toHaveBeenCalledTimes(1)
  expect(write).toHaveBeenCalledWith('POST', '/api/v1/constraints', {
    name: '教师须为成员',
    targetType: 'UR',
    kind: 'COOCCURRENCE',
    dependentId: 22,
    requiredIds: [11],
  })
})
