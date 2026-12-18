import { adminMock } from '@/mocks/handlers/admin.mock'

/**
 * API quản trị. Backend chưa có API admin nên luôn dùng mock, kể cả khi `VITE_USE_MOCK=false`.
 * Khi backend có API: viết `adminHttp` cùng signature với `adminMock` (gọi `http` như `restaurant.api.ts`) rồi
 * đổi dòng dưới thành `env.useMock ? adminMock : adminHttp`.
 */
export const adminApi: typeof adminMock = adminMock
