import { siteConfig } from '@/config/site'

export type LegalDoc = 'terms' | 'privacy'

export interface LegalSection {
  heading: string
  paragraphs?: string[]
  bullets?: string[]
}

const { name } = siteConfig

const contact: LegalSection = {
  heading: 'Liên hệ',
  paragraphs: ['Có thắc mắc, bạn gọi 0865 205 608 hoặc gửi email tới hongquan272005@gmail.com.'],
}

/** Ngày áp dụng hiện trên hộp thoại */
export const LEGAL_EFFECTIVE_DATE = '19/12/2026'

/** Nội dung minh hoạ cho dự án học tập, không phải văn bản pháp lý */
export const LEGAL_DOCS: Record<LegalDoc, { label: string; sections: LegalSection[] }> = {
  terms: {
    label: 'Điều khoản sử dụng',
    sections: [
      {
        heading: 'Phạm vi áp dụng',
        paragraphs: [
          `Điều khoản này áp dụng khi bạn tạo tài khoản và đặt món trên ${name}. ${name} kết nối bạn với quán ăn và tài xế: quán chuẩn bị món, tài xế giao tới địa chỉ bạn chọn.`,
        ],
      },
      {
        heading: 'Tài khoản của bạn',
        bullets: [
          'Dùng thông tin thật khi đăng ký; mỗi người một tài khoản.',
          'Giữ kín mật khẩu, không chia sẻ tài khoản cho người khác.',
          'Thấy tài khoản có dấu hiệu bị dùng trái phép, đổi mật khẩu và báo tổng đài ngay.',
        ],
      },
      {
        heading: 'Đặt món và thanh toán',
        paragraphs: [
          'Giá món, phí giao và ưu đãi hiện đầy đủ ở bước xác nhận đơn. Số tiền bạn trả đúng bằng số tiền hiện ở bước đó, không phát sinh thêm.',
          'Đơn được tính là thành công khi quán bấm nhận đơn. Quán hết món hoặc đóng cửa, đơn tự huỷ và bạn không mất phí.',
        ],
      },
      {
        heading: 'Huỷ đơn và hoàn tiền',
        bullets: [
          'Huỷ miễn phí trước khi quán nhận đơn.',
          'Quán đã bắt đầu nấu thì huỷ đơn vẫn tính tiền món, không tính phí giao.',
          'Món sai, thiếu hoặc hỏng: báo trong 24 giờ kèm ảnh, chúng tôi hoàn tiền hoặc giao lại món khác.',
        ],
      },
      {
        heading: 'Mã khuyến mãi',
        paragraphs: [
          'Mỗi mã có điều kiện và hạn dùng riêng, ghi rõ ở trang ưu đãi. Mã không quy đổi thành tiền mặt. Đơn dùng mã sai điều kiện hoặc có dấu hiệu gian lận sẽ bị bỏ ưu đãi.',
        ],
      },
      {
        heading: 'Những việc không được làm',
        bullets: [
          'Đặt đơn ảo, bom hàng hoặc lập nhiều tài khoản để săn mã.',
          'Xúc phạm, quấy rối tài xế hay nhân viên quán.',
          'Can thiệp, dò lỗi hay làm gián đoạn hệ thống.',
        ],
        paragraphs: ['Vi phạm các điều trên, tài khoản có thể bị khoá tạm thời hoặc vĩnh viễn.'],
      },
      {
        heading: 'Thay đổi điều khoản',
        paragraphs: [
          'Khi sửa điều khoản, chúng tôi báo trước ít nhất 7 ngày qua email và trên ứng dụng. Bạn tiếp tục đặt món sau ngày áp dụng nghĩa là đồng ý với bản mới.',
        ],
      },
      contact,
    ],
  },
  privacy: {
    label: 'Chính sách bảo mật',
    sections: [
      {
        heading: 'Thông tin chúng tôi thu thập',
        bullets: [
          'Khi đăng ký: tên đăng nhập, email, số điện thoại.',
          'Khi đặt món: địa chỉ giao, món đã đặt, ghi chú cho quán và tài xế.',
          'Khi dùng ứng dụng: loại trình duyệt, thời điểm đăng nhập, để giữ phiên đăng nhập và phát hiện gian lận.',
        ],
      },
      {
        heading: 'Dùng thông tin để làm gì',
        bullets: [
          'Chuyển đơn tới quán, tìm tài xế và giao món tới bạn.',
          'Gọi hoặc nhắn cho bạn khi đơn có vấn đề.',
          'Gửi ưu đãi, chỉ khi bạn đồng ý; tắt lúc nào cũng được.',
          'Phát hiện đơn ảo, tài khoản giả và hành vi gian lận.',
        ],
      },
      {
        heading: 'Chia sẻ với ai',
        paragraphs: [
          'Quán chỉ thấy tên và món bạn đặt. Tài xế thấy tên, số điện thoại và địa chỉ giao của đơn đang giao, và không còn xem được sau khi giao xong.',
          'Chúng tôi không bán thông tin của bạn. Chỉ cung cấp cho cơ quan nhà nước khi pháp luật yêu cầu.',
        ],
      },
      {
        heading: 'Bảo vệ tài khoản',
        paragraphs: [
          `Mật khẩu được băm một chiều trước khi lưu, nên cả nhân viên ${name} cũng không xem được. Phiên đăng nhập nằm trong cookie HttpOnly, mã chạy trên trang web không đọc được.`,
        ],
      },
      {
        heading: 'Cookie',
        paragraphs: [
          'Chúng tôi chỉ dùng cookie cần thiết để giữ bạn đăng nhập, không dùng cookie quảng cáo hay theo dõi trên trang khác.',
        ],
      },
      {
        heading: 'Lưu trữ và xoá',
        paragraphs: [
          'Thông tin được giữ trong thời gian tài khoản còn hoạt động. Khi bạn xoá tài khoản, thông tin cá nhân được xoá trong 30 ngày, trừ hoá đơn phải lưu theo quy định về thuế.',
        ],
      },
      {
        heading: 'Quyền của bạn',
        bullets: [
          'Xem và sửa thông tin cá nhân trong trang tài khoản.',
          'Yêu cầu bản sao dữ liệu của bạn.',
          'Yêu cầu xoá tài khoản và dữ liệu đi kèm.',
        ],
      },
      contact,
    ],
  },
}
