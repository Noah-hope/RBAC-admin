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
        return Response.json([{ id: 1, name: '教务' }])
      case '/api/v1/applications/1/permissions':
        return Response.json([
          { id: 31, name: '课程' },
          { id: 32, name: '学期' },
          { id: 33, name: '新增课程' },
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
it('显示共现方向并在编辑时保留全部前置项', async () => {
  expect(view.text()).toContain('教师 需要 成员')
  await click('编辑')
  expect(document.querySelectorAll('#constraint-form input:checked')).toHaveLength(1)
  document
    .querySelector<HTMLInputElement>('#constraint-form input[type=checkbox]:not(:checked)')!
    .click()
  await click('保存约束')
  expect(write).toHaveBeenCalledWith('PUT', '/api/v1/constraints/5', {
    name: '教学资格',
    kind: 'COOCCURRENCE',
    targetType: 'UR',
    dependentId: 22,
    requiredIds: [11, 12],
  })
})
it('权限共现请求只包含依赖项和前置项', async () => {
  await click('新增约束')
  await select('#rule-name', '新增课程的前提')
  await select('label:first-child select', 'RP')
  await select('label:nth-child(2) select', 'COOCCURRENCE')
  await select('#dependent', '33')
  const choices = document.querySelectorAll<HTMLInputElement>(
    '#constraint-form input[type=checkbox]',
  )
  expect(choices).toHaveLength(2)
  for (const choice of choices) {
    choice.click()
    await flushPromises()
  }
  await click('保存约束')
  expect(write).toHaveBeenCalledWith('POST', '/api/v1/constraints', {
    name: '新增课程的前提',
    targetType: 'RP',
    kind: 'COOCCURRENCE',
    dependentId: 33,
    requiredIds: [31, 32],
  })
})
it('基数约束允许上限为零', async () => {
  await click('新增约束')
  await select('#rule-name', '冻结授权')
  await select('#member', '11')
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
it('互斥至少两项，切换约束类型后不携带多余字段', async () => {
  await click('编辑')
  await select('label:nth-child(2) select', 'MUTEX')
  const choices = document.querySelectorAll<HTMLInputElement>(
    '#constraint-form input[type=checkbox]',
  )
  choices[0]!.click()
  await click('保存约束')
  expect(write).not.toHaveBeenCalled()
  expect(document.body.textContent).toContain('互斥组至少选择两项')
  choices[1]!.click()
  await click('保存约束')
  expect(write).toHaveBeenCalledWith('PUT', '/api/v1/constraints/5', {
    name: '教学资格',
    targetType: 'UR',
    kind: 'MUTEX',
    memberIds: [22, 11],
  })
})
