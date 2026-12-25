import { reactive, computed } from 'vue'

/** 登录态与当前用户。 */
const state = reactive({
  token: localStorage.getItem('ai_exam_token') || '',
  user: JSON.parse(localStorage.getItem('ai_exam_user') || 'null')
})

export const auth = {
  state,
  isLoggedIn: computed(() => !!state.token),
  user: computed(() => state.user),
  role: computed(() => (state.user ? state.user.role : null)),

  set(token, user) {
    state.token = token
    state.user = user
    localStorage.setItem('ai_exam_token', token)
    localStorage.setItem('ai_exam_user', JSON.stringify(user))
  },
  clear() {
    state.token = ''
    state.user = null
    localStorage.removeItem('ai_exam_token')
    localStorage.removeItem('ai_exam_user')
  },
  has(...roles) {
    return state.user && roles.includes(state.user.role)
  }
}

/** 角色中文名。 */
export const ROLE_LABEL = {
  STUDENT: '学生',
  TEACHER: '教师',
  RESEARCH_LEADER: '教研组长',
  ACADEMIC_ADMIN: '教务管理员',
  SYS_ADMIN: '系统管理员'
}

/** 难度档中文名。 */
export const DIFFICULTY_LABEL = {
  1: '容易',
  2: '较易',
  3: '中等',
  4: '较难',
  5: '困难'
}

export const QUESTION_TYPE_LABEL = {
  SINGLE: '单选题',
  MULTI: '多选题',
  JUDGE: '判断题',
  BLANK: '填空题',
  SHORT: '简答题'
}

export const STATUS_LABEL = {
  DRAFT: '草稿',
  PENDING_REVIEW: '待审',
  PUBLISHED: '已发布',
  DISABLED: '已停用',
  PAPER_READY: '已成卷',
  IN_PROGRESS: '作答中',
  SUBMITTED: '已交卷',
  GRADED: '已阅卷',
  GRADING: '阅卷中',
  DIAGNOSED: '已诊断',
  ARCHIVED: '已归档'
}

export const MASTERY_LABEL = {
  MASTERED: '已掌握',
  BASIC: '基本掌握',
  WEAK: '薄弱',
  NOT_MASTERED: '未掌握'
}

export const CONFIDENCE_LABEL = { HIGH: '高', MEDIUM: '中', LOW: '低' }

export const LAYER_LABEL = {
  CONSOLIDATE: '巩固层',
  IMPROVE: '提升层',
  EXTEND: '拓展层'
}

export const AI_STATUS_LABEL = {
  NOT_APPLICABLE: '不适用',
  SUCCEEDED: '已生成建议',
  FAILED: '辅助评分未完成',
  SKIPPED: '辅助评分未完成'
}
