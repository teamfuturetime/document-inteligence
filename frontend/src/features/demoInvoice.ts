// Hand-labelled illustration only. Bounds are in pixels on the 1254 x 1254 artwork.
export const invoiceImage = {
  src: '/samples/invoice-may-mart.webp',
  width: 1254,
  height: 1254,
  alt: 'Hóa đơn giả lập Mây Mart gồm 8 mặt hàng, tổng 500.000 đồng',
};

export const details = [
  { label: 'Đơn vị bán hàng', value: 'Mây Mart', box: [42, 16, 442, 100] },
  { label: 'Số hóa đơn', value: '000128', box: [106, 245, 190, 58] },
  { label: 'Ngày hóa đơn', value: '12/10/2026', box: [965, 245, 272, 58] },
];
export const items = [
  { name: 'Gạo thơm 5 kg', quantity: 1, price: '125.000', amount: '125.000', top: 426 },
  { name: 'Sữa tươi', quantity: 2, price: '32.000', amount: '64.000', top: 506 },
  { name: 'Cà phê rang', quantity: 1, price: '85.000', amount: '85.000', top: 585 },
  { name: 'Trứng gà', quantity: 2, price: '30.000', amount: '60.000', top: 663 },
  { name: 'Bánh mì', quantity: 3, price: '10.000', amount: '30.000', top: 739 },
  { name: 'Trà xanh', quantity: 1, price: '46.000', amount: '46.000', top: 810 },
  { name: 'Nước cam', quantity: 2, price: '25.000', amount: '50.000', top: 883 },
  { name: 'Táo đỏ', quantity: 1, price: '40.000', amount: '40.000', top: 957 },
];
export const total = { label: 'Tổng thanh toán', value: '500.000 đ', box: [15, 1038, 1224, 118] };
