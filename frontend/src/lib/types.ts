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
}

export interface AuthResponse {
  token: string
  username: string
  expiresIn: number
  user: User
}

export interface AuthProviders {
  google: boolean
  github: boolean
  emailDelivery: boolean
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

export interface PracticeQuestion {
  id: number
  position: number
  prompt: string
  options: string[]
  chosenIndex: number | null
  correctIndex: number | null
  explanation: string | null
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
