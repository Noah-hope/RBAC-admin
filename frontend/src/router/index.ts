import { createRouter, createWebHistory } from 'vue-router'
import { useSession } from '../stores/session'

export const navigation = [
  {
    path: '/applications',
    title: '应用与权限',
    permission: 'application:view',
    icon: 'grid',
    description: '登记业务应用，维护菜单、按钮与接口关联。',
  },
  {
    path: '/roles',
    title: '角色管理',
    permission: 'role:view',
    icon: 'layers',
    description: '配置直接权限与角色继承，查看每项权限的实际来源。',
  },
  {
    path: '/organization',
    title: '用户与部门',
    permission: 'user:view',
    icon: 'departments',
    description: '维护组织结构、用户资料与账号状态。',
  },
  {
    path: '/assignments',
    title: '用户授权',
    permission: 'assignment:view',
    icon: 'users',
    description: '向管理范围内的用户分配或撤销角色。',
  },
  {
    path: '/constraints',
    title: '约束管理',
    permission: 'constraint:view',
    icon: 'shield',
    description: '管理角色分配和权限配置的基数、互斥与共现规则。',
  },
  {
    path: '/me',
    title: '我的权限',
    permission: 'permission:viewOwn',
    icon: 'key',
    description: '查看角色，以及各应用中可使用的菜单和按钮。',
  },
] as const

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: () => import('../views/LoginView.vue') },
    {
      path: '/',
      component: () => import('../layouts/AdminLayout.vue'),
      redirect: '/me',
      children: [
        { path: 'applications', component: () => import('../views/ApplicationsView.vue') },
        { path: 'roles', component: () => import('../views/RolesView.vue') },
        { path: 'organization', component: () => import('../views/UsersView.vue') },
        { path: 'assignments', component: () => import('../views/AssignmentsView.vue') },
        { path: 'constraints', component: () => import('../views/ConstraintsView.vue') },
        { path: 'me', component: () => import('../views/MyPermissionsView.vue') },
      ],
    },
    { path: '/:pathMatch(.*)*', component: () => import('../views/NotFoundView.vue') },
  ],
})
router.beforeEach(async (to) => {
  const session = useSession()
  await session.restore()
  if (to.path !== '/login' && !session.user)
    return { path: '/login', query: { redirect: to.fullPath } }
  if (to.path === '/login' && session.user) return '/me'
})
