export const mockSummary = {
  bookingId: 101,
  performanceTitle: '위키드 오리지널 내한공연',
  startAt: '2026-11-15 19:00',
  venueName: '블루스퀘어 신한카드홀',
  seats: ['R석 1층 A구역 12열 8번', 'R석 1층 A구역 12열 9번'],
  totalAmount: 320000,
  discountAmount: 20000,
  availablePoints: 300000,
  bookingFee: 4000,
  buyerName: '테스트 사용자',
  buyerEmail: 'tester@example.com',
  availableCoupons: [],
};

export const mockTickets = [
  {
    ticketId: 1,
    performanceTitle: '위키드 오리지널 내한공연',
    startAt: '2026-11-15 19:00',
    venueName: '블루스퀘어 신한카드홀',
    seatLabel: 'R석 1층 A구역 12열 8번',
    seatGrade: 'R석',
    ticketNumber: 'TO-20261115-0001',
    qrToken: 'ticketon-demo-ticket-1',
    status: 'ISSUED',
  },
  {
    ticketId: 2,
    performanceTitle: '위키드 오리지널 내한공연',
    startAt: '2026-11-15 19:00',
    venueName: '블루스퀘어 신한카드홀',
    seatLabel: 'R석 1층 A구역 12열 9번',
    seatGrade: 'R석',
    ticketNumber: 'TO-20261115-0002',
    qrToken: 'ticketon-demo-ticket-2',
    status: 'ISSUED',
  },
];
