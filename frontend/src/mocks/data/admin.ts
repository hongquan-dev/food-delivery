import type {
  AdminNotification,
  AdminOrder,
  AdminPromotion,
  AdminRestaurant,
  AdminUser,
  DriverProfile,
  RestaurantNotificationData,
} from '@/features/admin/types'

/*
 * Dữ liệu giả cho trang quản trị. Mốc thời gian tính lùi từ lúc tải trang để "chờ 2 ngày", "5 phút trước" luôn có nghĩa.
 */
const ago = (hours: number) => new Date(Date.now() - hours * 3_600_000).toISOString()
const ahead = (days: number) => new Date(Date.now() + days * 86_400_000).toISOString()

export const seedAdminRestaurants: AdminRestaurant[] = [
  {
    id: 101,
    ownerUserId: 21,
    name: 'Bánh cuốn Bà Hoành',
    address: '66 Tô Hiến Thành, Hai Bà Trưng, Hà Nội',
    phoneNumber: '+84904112233',
    description: 'Bánh cuốn tráng tay, chả quế, nước chấm pha theo kiểu cũ.',
    status: 'PENDING',
    reviewNote: null,
    submittedAt: ago(52),
    reviewedAt: null,
    createdAt: ago(52),
  },
  {
    id: 102,
    ownerUserId: 22,
    name: 'Cơm tấm Út Lan',
    address: '18 Nguyễn Trãi, Quận 1, TP. Hồ Chí Minh',
    phoneNumber: '+84938221100',
    description: 'Sườn nướng than, bì chả, mở từ 6 giờ sáng.',
    status: 'PENDING',
    reviewNote: null,
    submittedAt: ago(26),
    reviewedAt: null,
    createdAt: ago(30),
  },
  {
    id: 103,
    ownerUserId: 23,
    name: 'Bún chả Hương Liên 2',
    address: '24 Lê Văn Hưu, Hai Bà Trưng, Hà Nội',
    phoneNumber: '+84983445566',
    description: null,
    status: 'PENDING',
    reviewNote: null,
    submittedAt: ago(5),
    reviewedAt: null,
    createdAt: ago(5),
  },
  {
    id: 104,
    ownerUserId: 24,
    name: 'Trà sữa Mây',
    address: '102 Cầu Giấy, Cầu Giấy, Hà Nội',
    phoneNumber: '+84977889900',
    description: 'Trà sữa nướng, topping nấu trong ngày.',
    status: 'PENDING',
    reviewNote: null,
    submittedAt: ago(0.6),
    reviewedAt: null,
    createdAt: ago(0.6),
  },
  {
    id: 105,
    ownerUserId: 25,
    name: 'Phở Thìn 13 Lò Đúc',
    address: '13 Lò Đúc, Hai Bà Trưng, Hà Nội',
    phoneNumber: '+84912003344',
    description: 'Phở bò tái lăn, nước dùng ninh xương 12 tiếng.',
    status: 'ACTIVE',
    reviewNote: null,
    submittedAt: ago(24 * 40),
    reviewedAt: ago(24 * 39),
    createdAt: ago(24 * 40),
  },
  {
    id: 106,
    ownerUserId: 26,
    name: 'Bánh mì Phượng Hội An',
    address: '2B Phan Châu Trinh, Hội An, Quảng Nam',
    phoneNumber: '+84935667788',
    description: null,
    status: 'ACTIVE',
    reviewNote: null,
    submittedAt: ago(24 * 22),
    reviewedAt: ago(24 * 21),
    createdAt: ago(24 * 22),
  },
  {
    id: 107,
    ownerUserId: 27,
    name: 'Lẩu dê 88',
    address: '88 Trần Khát Chân, Hai Bà Trưng, Hà Nội',
    phoneNumber: '+84966554433',
    description: 'Lẩu dê, dê nướng tảng.',
    status: 'REJECTED',
    reviewNote: 'Địa chỉ không khớp giấy phép kinh doanh. Cập nhật địa chỉ rồi gửi lại.',
    submittedAt: ago(24 * 6),
    reviewedAt: ago(24 * 5),
    createdAt: ago(24 * 6),
  },
  {
    id: 108,
    ownerUserId: 28,
    name: 'Ốc đảo Cô Ba',
    address: '212 Xóm Chiếu, Quận 4, TP. Hồ Chí Minh',
    phoneNumber: '+84909998877',
    description: 'Ốc len xào dừa, sò điệp nướng mỡ hành.',
    status: 'SUSPENDED',
    reviewNote: 'Nhiều đơn bị huỷ vì quán báo hết món. Tạm ẩn tới khi quán cập nhật thực đơn.',
    submittedAt: ago(24 * 90),
    reviewedAt: ago(24 * 3),
    createdAt: ago(24 * 90),
  },
]

export const seedAdminUsers: AdminUser[] = [
  ['demo', 'CUSTOMER', true, 24 * 330],
  ['bi.khoa', 'CUSTOMER', false, 24 * 290],
  ['chu.quan', 'RESTAURANT_OWNER', true, 24 * 28],
  ['quantri', 'ADMIN', true, 24 * 400],
  ['linh.nguyen', 'CUSTOMER', true, 24 * 12],
  ['tuan.anh.94', 'CUSTOMER', true, 24 * 3],
  ['pho.thin.13', 'RESTAURANT_OWNER', true, 24 * 40],
  ['oc.dao.co.ba', 'RESTAURANT_OWNER', true, 24 * 90],
  ['taixe.hung', 'DRIVER', true, 24 * 60],
  ['taixe.mai', 'DRIVER', true, 24 * 2],
  ['spam.0912', 'CUSTOMER', false, 24 * 1],
  ['thu.ha', 'CUSTOMER', true, 7],
].map(([username, role, active, hoursAgo], index) => ({
  id: index + 1,
  username: username as string,
  email: `${(username as string).replace(/\./g, '')}@angi.vn`,
  phoneNumber: `+849${String(10_000_000 + index * 7_654_321).slice(0, 8)}`,
  role: role as AdminUser['role'],
  active: active as boolean,
  createdAt: ago(hoursAgo as number),
}))

export const seedDriverProfiles: DriverProfile[] = [
  {
    id: 301,
    userId: 10,
    fullName: 'Trần Thị Mai',
    phoneNumber: '+84971234001',
    vehicle: 'Honda Vision',
    licensePlate: '29H1-456.78',
    area: 'Cầu Giấy, Hà Nội',
    status: 'PENDING',
    reviewNote: null,
    submittedAt: ago(30),
  },
  {
    id: 302,
    userId: 31,
    fullName: 'Lê Văn Phúc',
    phoneNumber: '+84971234002',
    vehicle: 'Yamaha Sirius',
    licensePlate: '59X2-123.45',
    area: 'Quận 3, TP. Hồ Chí Minh',
    status: 'PENDING',
    reviewNote: null,
    submittedAt: ago(3),
  },
  {
    id: 303,
    userId: 9,
    fullName: 'Phạm Quốc Hùng',
    phoneNumber: '+84971234003',
    vehicle: 'Honda Wave Alpha',
    licensePlate: '30F5-998.12',
    area: 'Đống Đa, Hà Nội',
    status: 'APPROVED',
    reviewNote: null,
    submittedAt: ago(24 * 60),
  },
  {
    id: 304,
    userId: 32,
    fullName: 'Ngô Thanh Tâm',
    phoneNumber: '+84971234004',
    vehicle: 'Honda Air Blade',
    licensePlate: '43C1-777.01',
    area: 'Hải Châu, Đà Nẵng',
    status: 'REJECTED',
    reviewNote: 'Ảnh bằng lái bị mờ, không đọc được số. Chụp lại rõ hơn rồi gửi lại.',
    submittedAt: ago(24 * 4),
  },
]

const ORDER_ROWS: [string, string, string | null, number, number, AdminOrder['status'], number][] =
  [
    ['Linh Nguyễn', 'Phở Thìn 13 Lò Đúc', 'Phạm Quốc Hùng', 2, 130_000, 'DELIVERING', 0.3],
    ['Tuấn Anh', 'Bánh mì Phượng Hội An', null, 3, 105_000, 'PLACED', 0.1],
    ['Thu Hà', 'Phở Thìn 13 Lò Đúc', null, 1, 65_000, 'PREPARING', 0.4],
    ['demo', 'Bánh mì Phượng Hội An', 'Trần Văn Bình', 4, 152_000, 'DELIVERED', 2],
    ['Linh Nguyễn', 'Ốc đảo Cô Ba', null, 5, 310_000, 'CANCELLED', 26],
    ['Minh Châu', 'Phở Thìn 13 Lò Đúc', 'Phạm Quốc Hùng', 2, 140_000, 'DELIVERED', 3],
    ['Hoàng Long', 'Bánh mì Phượng Hội An', 'Trần Văn Bình', 2, 70_000, 'DELIVERED', 5],
    ['Thu Hà', 'Phở Thìn 13 Lò Đúc', 'Phạm Quốc Hùng', 3, 195_000, 'DELIVERED', 7],
    ['Quang Huy', 'Bánh mì Phượng Hội An', null, 1, 35_000, 'CANCELLED', 8],
    ['Minh Châu', 'Phở Thìn 13 Lò Đúc', 'Trần Văn Bình', 2, 130_000, 'DELIVERED', 30],
    ['Tuấn Anh', 'Phở Thìn 13 Lò Đúc', 'Phạm Quốc Hùng', 1, 65_000, 'DELIVERED', 50],
    ['Hoàng Long', 'Ốc đảo Cô Ba', 'Trần Văn Bình', 6, 420_000, 'DELIVERED', 80],
  ]

export const seedAdminOrders: AdminOrder[] = ORDER_ROWS.map(
  ([customerName, restaurantName, driverName, itemCount, total, status, hoursAgo], index) => ({
    id: 5000 + index,
    code: `AG${String(261218_0420 - index * 37).slice(-8)}`,
    customerName,
    restaurantName,
    driverName,
    itemCount,
    total,
    status,
    createdAt: ago(hoursAgo),
  }),
)

export const seedAdminPromotions: AdminPromotion[] = [
  {
    id: 401,
    code: 'ANGIMOI',
    title: 'Giảm cho đơn đầu tiên',
    discountType: 'PERCENT',
    discountValue: 50,
    minOrder: 0,
    usedCount: 1_284,
    usageLimit: 5_000,
    active: true,
    endsAt: ahead(45),
  },
  {
    id: 402,
    code: 'FREESHIP',
    title: 'Miễn phí giao cho đơn từ 100k',
    discountType: 'AMOUNT',
    discountValue: 25_000,
    minOrder: 100_000,
    usedCount: 3_920,
    usageLimit: 4_000,
    active: true,
    endsAt: ahead(4),
  },
  {
    id: 403,
    code: 'TRUAVUI',
    title: 'Bữa trưa 11–13h',
    discountType: 'AMOUNT',
    discountValue: 20_000,
    minOrder: 80_000,
    usedCount: 612,
    usageLimit: 2_000,
    active: false,
    endsAt: ahead(20),
  },
  {
    id: 404,
    code: 'NOEL26',
    title: 'Giáng sinh ấm',
    discountType: 'PERCENT',
    discountValue: 20,
    minOrder: 150_000,
    usedCount: 0,
    usageLimit: 1_000,
    active: true,
    endsAt: ahead(9),
  },
]

type NotificationSeed = [
  type: AdminNotification['type'],
  restaurant: Pick<AdminRestaurant, 'id' | 'ownerUserId' | 'name' | 'address' | 'phoneNumber'>,
  /** Lúc chủ quán gửi, tính lùi theo giờ */
  hoursAgo: number,
  /** Lúc admin đọc, tính lùi theo giờ; `null` là chưa đọc */
  readHoursAgo: number | null,
  previousReviewNote?: string,
]

const restaurantById = (id: number) => seedAdminRestaurants.find((r) => r.id === id)!

// Quán cũ đã duyệt xong, không còn trong danh sách duyệt: chỉ để danh sách thông báo dài hơn một trang (20 cái)
const OLDER_RESTAURANTS: [string, string][] = [
  ['Bún bò Cô Hạnh', '45 Nguyễn Du, Quận 1, TP. Hồ Chí Minh'],
  ['Chè Bà Tư', '88 Nguyễn Tri Phương, Quận 10, TP. Hồ Chí Minh'],
  ['Bánh xèo Sông Hậu', '204 Nam Kỳ Khởi Nghĩa, Quận 3, TP. Hồ Chí Minh'],
  ['Gà nướng Phố Núi', '15 Kỳ Đồng, Quận 3, TP. Hồ Chí Minh'],
  ['Phở bò Hàng Chiếu', '10 Hàng Chiếu, Hoàn Kiếm, Hà Nội'],
  ['Bún đậu Ngõ Gạch', '31 Ngõ Gạch, Hoàn Kiếm, Hà Nội'],
  ['Xôi gấc Bà Liên', '35 Nguyễn Hữu Huân, Hoàn Kiếm, Hà Nội'],
  ['Bánh canh cua Út Hiền', '87 Trần Khắc Chân, Quận 1, TP. Hồ Chí Minh'],
  ['Cháo lòng Cô Sáu', '9 Cao Thắng, Quận 3, TP. Hồ Chí Minh'],
  ['Mì Quảng Hội An Xưa', '19 Trần Bình Trọng, Hải Châu, Đà Nẵng'],
  ['Bún chả cá Biển Xanh', '109 Nguyễn Chí Thanh, Hải Châu, Đà Nẵng'],
  ['Nem nướng Dì Tám', '50 Phan Đình Phùng, Phú Nhuận, TP. Hồ Chí Minh'],
  ['Hủ tiếu Nam Vang Chú Ba', '381 Võ Văn Tần, Quận 3, TP. Hồ Chí Minh'],
  ['Bánh cuốn Ông Thịnh', '14 Hàng Gà, Hoàn Kiếm, Hà Nội'],
]

const NOTIFICATION_SEEDS: NotificationSeed[] = [
  ...OLDER_RESTAURANTS.map(([name, address], i): NotificationSeed => [
    'RESTAURANT_SUBMITTED',
    {
      id: 201 + i,
      ownerUserId: 41 + i,
      name,
      address,
      phoneNumber: `+8490${String(1_000_000 + i * 7_919).padStart(7, '0')}`,
    },
    24 * (80 - i * 5),
    24 * (80 - i * 5) - 2,
  ]),
  ['RESTAURANT_SUBMITTED', restaurantById(105), 24 * 40, 24 * 40 - 1],
  ['RESTAURANT_SUBMITTED', restaurantById(106), 24 * 23, 24 * 23 - 1],
  [
    'RESTAURANT_RESUBMITTED',
    restaurantById(106),
    24 * 22,
    24 * 22 - 1,
    'Số điện thoại không liên lạc được. Cập nhật số đúng rồi gửi lại.',
  ],
  ['RESTAURANT_SUBMITTED', restaurantById(107), 24 * 7, 24 * 7 - 3],
  ['RESTAURANT_SUBMITTED', restaurantById(101), 52, 50],
  ['RESTAURANT_SUBMITTED', restaurantById(102), 26, 20],
  ['RESTAURANT_SUBMITTED', restaurantById(103), 5, null],
  ['RESTAURANT_SUBMITTED', restaurantById(104), 0.6, null],
]

function toNotification(
  id: number,
  [type, restaurant, hoursAgo, readHoursAgo, previousReviewNote]: NotificationSeed,
): AdminNotification {
  const data: RestaurantNotificationData = {
    restaurantId: restaurant.id,
    ownerUserId: restaurant.ownerUserId,
    restaurantName: restaurant.name,
    address: restaurant.address,
    phoneNumber: restaurant.phoneNumber,
    submittedAt: ago(hoursAgo),
    previousReviewNote: previousReviewNote ?? null,
  }
  return {
    id,
    type,
    data: { ...data },
    // notification-service nhận sự kiện khoảng một giây sau khi chủ quán gửi
    createdAt: ago(hoursAgo - 1 / 3_600),
    readAt: readHoursAgo === null ? null : ago(readHoursAgo),
  }
}

/**
 * Thông báo của admin, chỉ hai loại backend đang có (D19), ID tăng theo lúc nhận như `IdUtils`. Quán khớp dữ liệu
 * giả ở trên; hơn 20 cái để thử "Xem thêm".
 */
export const seedAdminNotifications: AdminNotification[] = [...NOTIFICATION_SEEDS]
  .sort((a, b) => b[2] - a[2])
  .map((seed, i) => toNotification(900 + i, seed))

/** Thông báo "mới tới" khi đang mở trang: quán bị từ chối (107) gửi duyệt lại. */
export const incomingAdminNotification = (id: number): AdminNotification =>
  toNotification(id, [
    'RESTAURANT_RESUBMITTED',
    restaurantById(107),
    1 / 3_600,
    null,
    restaurantById(107).reviewNote ?? undefined,
  ])
