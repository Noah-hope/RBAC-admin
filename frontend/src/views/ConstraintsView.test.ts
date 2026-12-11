import { flushPromises, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import ConstraintsView from './ConstraintsView.vue'

const dependentMember = { id: 22, name: '课程教师' }
const prerequisiteMembers = [
  { id: 11, name: '课程查看员' },
  { id: 12, name: '教学成员' },
]
const rule = {
  id: 5,
  name: '课程角色共现',
  type: 'CO_OCCURRENCE',
  relation: 'USER_ROLE',
  status: 'ACTIVE',
  dependentMember,
  prerequisiteMembers,
}
const writeConstraint = vi.fn()
const list = <T>(items: T[]) => ({ items, page: 1, pageSize: 20, total: items.length })
let view: ReturnType<typeof mount>

beforeEach(async () => {
  writeConstraint.mockReset()
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const url = new URL(path, 'http://localhost')
    if (init?.method === 'POST' || init?.method === 'PUT') {
      writeConstraint(init.method, url.pathname, JSON.parse(init.body as string))
      return Response.json(rule)
    }
    switch (url.pathname) {
      case '/api/v1/constraints':
        return Response.json(list(url.searchParams.get('type') === 'CO_OCCURRENCE' ? [rule] : []))
      case '/api/v1/constraints/5':
        return Response.json(rule)
      case '/api/v1/roles':
        return Response.json(list([dependentMember, ...prerequisiteMembers]))
      case '/api/v1/permission-catalog':
        return Response.json({
          applications: [
            {
              id: 1,
              name: '课程管理系统',
              permissions: [
                { id: 31, name: '新建学期', code: 'term:create', parentId: 32 },
                { id: 32, name: '学期管理', code: 'term:view', parentId: null },
                { id: 33, name: '课程管理', code: 'course:view', parentId: null },
              ],
            },
          ],
        })
      default:
        throw new Error(`Unexpected request ${path}`)
    }
  })
  view = mount(ConstraintsView, { attachTo: document.body, global: { plugins: [ElementPlus] } })
  await view.get('button[aria-pressed]:last-child').trigger('click')
  await flushPromises()
})

afterEach(() => {
  view.unmount()
  vi.unstubAllGlobals()
})

it('shows the rule direction in details and keeps member names out of the list', async () => {
  const row = view.get('tbody tr')
  expect(row.text()).toContain(rule.name)
  expect(row.text()).not.toContain(dependentMember.name)
  expect(view.text()).not.toContain('管理角色分配和权限配置的基数、互斥与共现规则。')
  await row.get('button').trigger('click')
  await flushPromises()

  const details = view.get('[role="dialog"]')
  expect(details.text()).toContain('依赖项课程教师')
  expect(details.text()).toContain('前置项课程查看员教学成员')
  expect(details.text()).not.toContain('要么拥有组内全部')
})

it('edits a directional role rule and submits all selected prerequisites', async () => {
  await view.get('tbody tr').findAll('button')[1]!.trigger('click')
  await flushPromises()

  const form = view.get('#constraint-form')
  expect(form.get<HTMLSelectElement>('#constraint-dependent').element.value).toBe('22')
  expect(form.get<HTMLInputElement>('input[type="checkbox"][value="11"]').element.checked).toBe(
    true,
  )
  const second = form.get<HTMLInputElement>('input[type="checkbox"][value="12"]')
  expect(second.element.checked).toBe(true)
  await second.setValue(false)
  await form.trigger('submit')
  await flushPromises()

  expect(writeConstraint).toHaveBeenCalledWith('PUT', '/api/v1/constraints/5', {
    name: rule.name,
    type: 'CO_OCCURRENCE',
    relation: 'USER_ROLE',
    status: 'ACTIVE',
    dependentMemberId: 22,
    prerequisiteMemberIds: [11],
  })
})

it('creates a permission rule with one dependent and multiple prerequisites', async () => {
  const addButton = view.findAll('button').find((button) => button.text() === '新增共现约束')!
  await addButton.trigger('click')
  await flushPromises()

  const form = view.get('#constraint-form')
  await form.get('input[required]').setValue('学期权限共现')
  await form.get('#constraint-relation').setValue('ROLE_PERMISSION')
  await form.get('#constraint-dependent').setValue('31')
  expect(form.get<HTMLInputElement>('input[type="checkbox"][value="31"]').element.disabled).toBe(
    true,
  )
  expect(view.get<HTMLButtonElement>('button[form="constraint-form"]').element.disabled).toBe(true)
  await form.get('input[type="checkbox"][value="32"]').setValue(true)
  await form.get('input[type="checkbox"][value="33"]').setValue(true)
  expect(view.get<HTMLButtonElement>('button[form="constraint-form"]').element.disabled).toBe(false)
  expect(form.text()).not.toContain('term:create')
  await form.trigger('submit')
  await flushPromises()

  expect(writeConstraint).toHaveBeenCalledWith('POST', '/api/v1/constraints', {
    name: '学期权限共现',
    type: 'CO_OCCURRENCE',
    relation: 'ROLE_PERMISSION',
    status: 'ACTIVE',
    dependentMemberId: 31,
    prerequisiteMemberIds: [32, 33],
  })
})
