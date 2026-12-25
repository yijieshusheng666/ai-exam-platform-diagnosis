<template>
  <div>
    <h2 class="page-title">欢迎，{{ auth.user?.realName }}</h2>

    <div class="card">
      <div class="card-title">
        <Icon name="user" :size="18" /> 当前身份
      </div>
      <div class="row">
        <span class="tag primary">{{ ROLE_LABEL[auth.role] }}</span>
        <span class="muted">用户名 {{ auth.user?.username }}</span>
        <span v-if="auth.user?.noReviewPublish" class="tag success">
          <Icon name="check" :size="13" /> 免审直接发布
        </span>
      </div>
      <p class="muted small mt8">
        平台定位为面向学校教研组与培训机构的在线测评系统，形成「测—诊—练」闭环。
        学情诊断给出的是基于答题数据的统计推断，用于辅助教学决策，不作为学生评价的唯一依据。
      </p>
    </div>

    <div class="card">
      <div class="card-title"><Icon name="layers" :size="18" /> 功能入口</div>
      <div class="entry-grid">
        <router-link v-for="e in entries" :key="e.path" :to="e.path" class="entry">
          <div class="entry-icon"><Icon :name="e.icon" :size="22" /></div>
          <div class="entry-body">
            <div class="entry-title">{{ e.label }}</div>
            <div class="entry-desc">{{ e.desc }}</div>
          </div>
        </router-link>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import Icon from '@/components/Icon.vue'
import { auth, ROLE_LABEL } from '@/stores/auth'

const all = [
  { path: '/student/exams', label: '我的考试', icon: 'exam', desc: '在线作答、倒计时、自动保存、断线续答', roles: ['STUDENT'] },
  { path: '/student/report', label: '学情报告', icon: 'report', desc: '知识点掌握度、置信度与薄弱项', roles: ['STUDENT'] },
  { path: '/student/wrong-items', label: '错题本', icon: 'wrong', desc: '自动归集错题，可标记已掌握', roles: ['STUDENT'] },
  { path: '/student/practice', label: '我的练习', icon: 'practice', desc: '错题重练与分层练习', roles: ['STUDENT'] },
  { path: '/teacher/questions', label: '题库维护', icon: 'bank', desc: '五种题型录入、属性标注、批量导入', roles: ['TEACHER', 'RESEARCH_LEADER'] },
  { path: '/teacher/review', label: '题目审核', icon: 'review', desc: '审核通过后进入组卷池', roles: ['RESEARCH_LEADER'] },
  { path: '/teacher/papers', label: '自动组卷', icon: 'paper', desc: '约束配置、求解、缺口提示、微调', roles: ['TEACHER', 'RESEARCH_LEADER'] },
  { path: '/teacher/exams', label: '考试计划', icon: 'calendar', desc: '发布考试、试卷快照、成绩发布', roles: ['TEACHER', 'RESEARCH_LEADER', 'ACADEMIC_ADMIN'] },
  { path: '/teacher/class-report', label: '班级学情', icon: 'chart', desc: '平均掌握度、分布直方图、错误集中题目', roles: ['TEACHER', 'RESEARCH_LEADER', 'ACADEMIC_ADMIN', 'SYS_ADMIN'] },
  { path: '/teacher/layered-practice', label: '分层练习', icon: 'layers', desc: '系统建议分层、教师确认后生效', roles: ['TEACHER', 'RESEARCH_LEADER'] },
  { path: '/admin/statistics', label: '教务统计', icon: 'report', desc: '按班级、学科、知识点多维统计', roles: ['TEACHER', 'RESEARCH_LEADER', 'ACADEMIC_ADMIN', 'SYS_ADMIN'] },
  { path: '/admin/accounts', label: '组织与账号', icon: 'users', desc: '学校、年级、班级、账号、角色', roles: ['SYS_ADMIN', 'ACADEMIC_ADMIN', 'RESEARCH_LEADER', 'TEACHER'] },
  { path: '/admin/audit-logs', label: '操作审计', icon: 'shield', desc: '题目修改、成绩调整、导出等敏感操作', roles: ['SYS_ADMIN', 'ACADEMIC_ADMIN'] }
]

const entries = computed(() => all.filter((e) => auth.has(...e.roles)))
</script>

<style scoped>
.entry-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(300px, 1fr)); gap: 12px; }
.entry {
  display: flex; gap: 14px; align-items: flex-start;
  border: 1px solid var(--border); border-radius: var(--radius);
  padding: 14px 16px; color: inherit; background: #fff;
  transition: border-color .15s, box-shadow .15s, transform .15s;
}
.entry:hover {
  border-color: var(--primary-soft-border);
  box-shadow: var(--shadow);
  color: inherit;
  transform: translateY(-1px);
}
.entry-icon {
  width: 40px; height: 40px; border-radius: 10px; flex-shrink: 0;
  background: var(--primary-soft); color: var(--primary);
  display: flex; align-items: center; justify-content: center;
}
.entry:hover .entry-icon { background: var(--primary); color: #fff; }
.entry-title { font-weight: 600; margin-bottom: 2px; }
.entry-desc { color: var(--muted); font-size: 12px; line-height: 1.55; }
</style>
