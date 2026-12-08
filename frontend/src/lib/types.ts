// Shapes of the JSON the Spring Boot API sends and accepts.

export type Role = 'USER' | 'ADMIN' | 'SUPER_ADMIN'
export type UserType = 'DEVELOPER' | 'NON_DEVELOPER'
export type AccountStatus = 'ACTIVE' | 'SUSPENDED'

export interface User {
  id: number
  username: string
  email: string | null
  emailVerified: boolean
  displayName: string | null
  role: Role
  userType: UserType | null
  timezone: string
  onboarded: boolean
  hasPassword: boolean
  createdAt: string
  dailyGoalMinutes: number | null
  weeklyGoalMinutes: number | null
  phone: string | null
  phoneVerified: boolean
  twoFactorEnabled: boolean
}

/** With two-factor sign-in on, the first answer has no token: only twoFactorRequired and a challenge. */
export interface AuthResponse {
  token: string | null
  username: string
  expiresIn: number
  user: User | null
  twoFactorRequired: boolean
  challenge: string | null
}

export interface AuthProviders {
  google: boolean
  github: boolean
  emailDelivery: boolean
  phone: boolean
}

export interface Subject {
  id: number
  name: string
}

export interface StudySession {
  id: number
  topic: string
  durationMinutes: number
  sessionDate: string
  notes: string | null
  subjectName: string
  subjectId: number
}

export interface Paged<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface Task {
  id: number
  title: string
  notes: string | null
  subjectId: number | null
  subjectName: string | null
  autoReset: boolean
  repeatDays: number[]
  dueDate: string | null
  dueTime: string | null
  reminderEnabled: boolean
  done: boolean
  scheduledToday: boolean
  overdue: boolean
  streak: number
}

export interface TaskInput {
  title: string
  notes: string | null
  subjectId: number | null
  autoReset: boolean
  repeatDays: number[]
  dueDate: string | null
  dueTime: string | null
  reminderEnabled: boolean
}

export interface Stats {
  minutesToday: number
  minutesThisWeek: number
  totalMinutes: number
  totalSessions: number
  studyStreakDays: number
  daily: { date: string; minutes: number }[]
  bySubject: { subject: string; minutes: number }[]
  dailyGoalMinutes: number | null
  weeklyGoalMinutes: number | null
}

export interface AppNotification {
  id: number
  type: string
  title: string
  body: string | null
  link: string | null
  read: boolean
  createdAt: string
}

export interface NotificationList {
  items: AppNotification[]
  unreadCount: number
}

export interface NotificationPreferences {
  email: boolean
  inApp: boolean
  sms: boolean
  whatsapp: boolean
  quietStart: string | null
  quietEnd: string | null
  phone: string | null
  emailUsable: boolean
  smsAvailable: boolean
  whatsappAvailable: boolean
}

export interface DeviceSession {
  id: number
  device: string | null
  ipAddress: string | null
  lastActiveAt: string
  current: boolean
}

export interface AdminUser {
  id: number
  username: string
  email: string | null
  emailVerified: boolean
  displayName: string | null
  role: Role
  userType: UserType | null
  status: AccountStatus
  createdAt: string
  lastLoginAt: string | null
  manageable: boolean
}

export interface AdminStats {
  totalUsers: number
  admins: number
  suspendedUsers: number
  signUpsLast7Days: number
  totalSubjects: number
  totalStudySessions: number
}

export interface AuditEntry {
  id: number
  action: string
  actorUserId: number | null
  actorName: string | null
  targetUserId: number | null
  detail: string | null
  ipAddress: string | null
  createdAt: string
}

export interface AiStatus {
  configured: boolean
  model: string
  dailyLimit: number
  usedToday: number
}

export interface AiConversation {
  id: number
  title: string
  topic: string | null
  subjectId: number | null
  subjectName: string | null
  updatedAt: string
}

export interface AiMessage {
  id: number
  role: 'user' | 'assistant'
  content: string
  createdAt: string
}

export interface AiConversationDetail {
  conversation: AiConversation
  messages: AiMessage[]
}

/** Everything that reveals the answer is null until the set has been submitted. */
export interface PracticeQuestion {
  id: number
  position: number
  type: 'MCQ' | 'SHORT'
  prompt: string
  options: string[]
  chosenIndex: number | null
  answerText: string | null
  correctIndex: number | null
  expectedAnswer: string | null
  correct: boolean | null
  feedback: string | null
  explanation: string | null
}

export interface TopicResult {
  topic: string
  sets: number
  questions: number
  correct: number
  accuracyPercent: number
}

export interface Announcement {
  id: number
  title: string
  body: string
  authorName: string | null
  createdAt: string
  expiresAt: string | null
}

export interface AdminProblem {
  id: number
  slug: string
  title: string
  difficulty: 'EASY' | 'MEDIUM' | 'HARD'
  category: 'DSA' | 'ML'
  published: boolean
  testCount: number
}

export interface ProblemInput {
  slug: string
  title: string
  difficulty: 'EASY' | 'MEDIUM' | 'HARD'
  category: 'DSA' | 'ML'
  tags: string[]
  statement: string
  published: boolean
  tests: { input: string; output: string; sample: boolean }[]
}

export interface PracticeSet {
  id: number
  topic: string
  difficulty: 'EASY' | 'MEDIUM' | 'HARD'
  subjectName: string | null
  questionCount: number
  correctCount: number | null
  completed: boolean
  createdAt: string
  questions: PracticeQuestion[] | null
}

export type CodeLanguage = 'PYTHON' | 'JAVA' | 'CPP' | 'JAVASCRIPT' | 'C' | 'GO' | 'PYTHON_ML'
export type RunStatus = 'OK' | 'COMPILE_ERROR' | 'RUNTIME_ERROR' | 'TIME_LIMIT' | 'JUDGE_ERROR'

export interface ProblemSummary {
  id: number
  slug: string
  title: string
  difficulty: 'EASY' | 'MEDIUM' | 'HARD'
  category: 'DSA' | 'ML'
  tags: string[]
  status: 'SOLVED' | 'ATTEMPTED' | null
}

export interface ProblemDetail {
  problem: ProblemSummary
  statement: string
  samples: { input: string; output: string }[]
  hiddenTestCount: number
  languages: { id: CodeLanguage; label: string; starterCode: string }[]
}

export interface RunOutput {
  status: RunStatus
  stdout: string | null
  errorOutput: string | null
  timeMs: number | null
  memoryKb: number | null
}

export interface SampleResult {
  input: string | null
  expected: string | null
  run: RunOutput
  passed: boolean
}

export interface SubmissionResult {
  id: number
  verdict: string
  passed: number
  total: number
  runtimeMs: number | null
  failedCase: number | null
  failure: SampleResult | null
}

export interface SubmissionSummary {
  id: number
  language: CodeLanguage
  verdict: string
  passed: number
  total: number
  runtimeMs: number | null
  createdAt: string
  code: string
}

export interface CodeProgress {
  solved: number
  total: number
  easySolved: number
  mediumSolved: number
  hardSolved: number
}

export interface CodeforcesProblem {
  id: string
  name: string
  rating: number | null
  tags: string[]
  solvedCount: number
  url: string
  solved: boolean
}

export interface CodeforcesPage {
  content: CodeforcesProblem[]
  page: number
  totalPages: number
  totalElements: number
  handle: string | null
  solvedByYou: number
  notice: string | null
}

export interface SpotifyStatus {
  configured: boolean
  connected: boolean
  displayName: string | null
  premium: boolean
}
