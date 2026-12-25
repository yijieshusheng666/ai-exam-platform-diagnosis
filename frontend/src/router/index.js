import { createRouter, createWebHistory } from 'vue-router'
import { auth } from '@/stores/auth'

const routes = [
  { path: '/login', name: 'login', component: () => import('@/views/Login.vue'), meta: { public: true } },

  {
    path: '/',
    component: () => import('@/layouts/AppLayout.vue'),
    children: [
      { path: '', redirect: '/home' },
      { path: 'home', name: 'home', component: () => import('@/views/Home.vue') },

      // 学生端
      { path: 'student/exams', name: 'student-exams', component: () => import('@/views/student/ExamList.vue'), meta: { roles: ['STUDENT'] } },
      { path: 'student/exams/:id/take', name: 'student-take', component: () => import('@/views/student/ExamTake.vue'), meta: { roles: ['STUDENT'] } },
      { path: 'student/report', name: 'student-report', component: () => import('@/views/student/MyReport.vue'), meta: { roles: ['STUDENT'] } },
      { path: 'student/wrong-items', name: 'student-wrong', component: () => import('@/views/student/WrongBook.vue'), meta: { roles: ['STUDENT'] } },
      { path: 'student/practice', name: 'student-practice', component: () => import('@/views/student/Practice.vue'), meta: { roles: ['STUDENT'] } },

      // 教师端
      { path: 'teacher/questions', name: 'teacher-questions', component: () => import('@/views/teacher/QuestionBank.vue'), meta: { roles: ['TEACHER', 'RESEARCH_LEADER'] } },
      { path: 'teacher/knowledge-points', name: 'teacher-kp', component: () => import('@/views/teacher/KnowledgePoints.vue'), meta: { roles: ['TEACHER', 'RESEARCH_LEADER', 'ACADEMIC_ADMIN', 'SYS_ADMIN'] } },
      { path: 'teacher/review', name: 'teacher-review', component: () => import('@/views/teacher/QuestionReview.vue'), meta: { roles: ['RESEARCH_LEADER'] } },
      { path: 'teacher/papers', name: 'teacher-papers', component: () => import('@/views/teacher/PaperGenerate.vue'), meta: { roles: ['TEACHER', 'RESEARCH_LEADER'] } },
      { path: 'teacher/exams', name: 'teacher-exams', component: () => import('@/views/teacher/ExamManage.vue'), meta: { roles: ['TEACHER', 'RESEARCH_LEADER', 'ACADEMIC_ADMIN'] } },
      { path: 'teacher/grading/:examId', name: 'teacher-grading', component: () => import('@/views/teacher/Grading.vue'), meta: { roles: ['TEACHER', 'RESEARCH_LEADER', 'ACADEMIC_ADMIN'] } },
      { path: 'teacher/class-report', name: 'teacher-class-report', component: () => import('@/views/teacher/ClassReport.vue'), meta: { roles: ['TEACHER', 'RESEARCH_LEADER', 'ACADEMIC_ADMIN', 'SYS_ADMIN'] } },
      { path: 'teacher/layered-practice', name: 'teacher-layered', component: () => import('@/views/teacher/LayeredPractice.vue'), meta: { roles: ['TEACHER', 'RESEARCH_LEADER'] } },

      // 教务与管理员
      { path: 'admin/statistics', name: 'admin-statistics', component: () => import('@/views/admin/Statistics.vue'), meta: { roles: ['TEACHER', 'RESEARCH_LEADER', 'ACADEMIC_ADMIN', 'SYS_ADMIN'] } },
      { path: 'admin/accounts', name: 'admin-accounts', component: () => import('@/views/admin/OrgAccounts.vue'), meta: { roles: ['SYS_ADMIN', 'ACADEMIC_ADMIN', 'RESEARCH_LEADER', 'TEACHER'] } },
      { path: 'admin/audit-logs', name: 'admin-audit', component: () => import('@/views/admin/AuditLogs.vue'), meta: { roles: ['SYS_ADMIN', 'ACADEMIC_ADMIN'] } }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/home' }
]

const router = createRouter({ history: createWebHistory(), routes })

router.beforeEach((to) => {
  if (to.meta.public) return true
  if (!auth.state.token) return { name: 'login' }
  if (to.meta.roles && !auth.has(...to.meta.roles)) {
    return { name: 'home' }
  }
  return true
})

export default router
