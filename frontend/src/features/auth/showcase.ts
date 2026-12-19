import banhMi from '@/assets/dishes/banh-mi.jpg'
import bunBoHue from '@/assets/dishes/bun-bo-hue.jpg'
import bunDau from '@/assets/dishes/bun-dau.jpg'
import comTam from '@/assets/dishes/com-tam.jpg'
import goiCuon from '@/assets/dishes/goi-cuon.jpg'
import miQuang from '@/assets/dishes/mi-quang.jpg'
import pho from '@/assets/dishes/pho.jpg'
import xoi from '@/assets/dishes/xoi.jpg'

/** Nguồn ảnh có giấy phép CC BY / CC BY-SA, ghi lại để tra cứu (không hiện trên trang) */
export interface PhotoCredit {
  author: string
  license: string
  /** Trang ảnh gốc trên Wikimedia Commons */
  source: string
}

export interface ShowcaseDish {
  /** Dòng món trên thẻ đơn minh hoạ, kèm số lượng */
  order: string
  image: string
  credit?: PhotoCredit
}

/** Món cho phần minh hoạ trang đăng nhập/đăng ký. Ảnh từ Wikimedia Commons, cắt vuông 900px */
export const SHOWCASE_DISHES: ShowcaseDish[] = [
  {
    order: 'Phở bò tái nạm x2',
    image: pho,
    credit: {
      author: 'Phương Huy',
      license: 'CC BY-SA 4.0',
      source:
        'https://commons.wikimedia.org/wiki/File:M%C3%B3n_%C4%83n_%C4%90%C3%B4ng_H%C3%A0,_T%E1%BA%BFt_2022_(ph%E1%BB%9F_L%C3%BD_Qu%E1%BB%91c_s%C6%B0_%E1%BB%9F_c%C3%B4ng_vi%C3%AAn_C%E1%BB%8D_D%E1%BA%A7u)_(2).jpg',
    },
  },
  { order: 'Bún đậu mắm tôm x1', image: bunDau },
  {
    order: 'Xôi xéo x2',
    image: xoi,
    credit: {
      author: 'Viethavvh',
      license: 'CC BY-SA 4.0',
      source: 'https://commons.wikimedia.org/wiki/File:X%C3%B4i_x%C3%A9o.jpg',
    },
  },
  { order: 'Bánh mì chả cá x3', image: banhMi },
  { order: 'Cơm tấm sườn trứng x1', image: comTam },
  { order: 'Bún bò Huế x2', image: bunBoHue },
  {
    order: 'Gỏi cuốn tôm thịt x4',
    image: goiCuon,
    credit: {
      author: 'pelican',
      license: 'CC BY-SA 2.0',
      source: 'https://commons.wikimedia.org/wiki/File:Homemade_spring_rolls_(7010969349).jpg',
    },
  },
  {
    order: 'Mì Quảng x1',
    image: miQuang,
    credit: {
      author: 'Chainwit.',
      license: 'CC BY 4.0',
      source: 'https://commons.wikimedia.org/wiki/File:Mi_Quang_Hoi_An_(2024).jpg',
    },
  },
]

export interface Showcase {
  dish: ShowcaseDish
  /** Mã đơn dạng "HQ4827" */
  orderCode: string
  /** Lúc quán nhận đơn (= lúc mở trang) */
  acceptedAt: Date
}

const randomInt = (min: number, max: number) => min + Math.floor(Math.random() * (max - min + 1))

/** Bốc ngẫu nhiên món và mã đơn cho một lần mở trang */
export const pickShowcase = (): Showcase => ({
  dish: SHOWCASE_DISHES[randomInt(0, SHOWCASE_DISHES.length - 1)],
  orderCode: `HQ${randomInt(1000, 9999)}`,
  acceptedAt: new Date(),
})
