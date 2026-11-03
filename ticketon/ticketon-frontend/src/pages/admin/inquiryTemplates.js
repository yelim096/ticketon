/*
1:1 문의 답변 템플릿 (관리자 문의 관리 화면에서 사용)
- 문구를 바꾸거나 버튼을 늘릴 때는 이 파일의 ANSWER_TEMPLATES 만 고치면 된다
- 정책이 바뀌면(취소 수수료·환불 기간 등) 여기 문구도 같이 바꿔야 함
*/

export const ANSWER_TEMPLATES = [
  {
    key: 'refund',
    label: '환불 안내',
    body: '예매 취소 후 환불은 결제 수단에 따라 영업일 기준 3~5일 정도 걸립니다. 카드 결제는 카드사 사정에 따라 조금 더 걸릴 수 있습니다.',
  },
  {
    key: 'cancelFee',
    label: '취소 수수료',
    body: '관람일 8일 전까지는 수수료 없이 전액 환불됩니다. 관람일 7일 전부터 4일 전까지는 카드 결제 금액의 20%, 3일 전부터 전날까지는 30%가 취소 수수료로 부과되며, 사용하신 포인트는 수수료 없이 모두 돌려드립니다. 공연 당일에는 취소가 불가능합니다.',
  },
  {
    key: 'seatChange',
    label: '좌석 변경 불가',
    body: '예매 완료 후에는 좌석 변경이 어렵습니다. 기존 예매를 취소하신 뒤 다시 예매해 주셔야 합니다.',
  },
  {
    key: 'paymentError',
    label: '결제 오류',
    body: '결제 중 오류가 발생해 결제가 승인되지 않았다면 금액은 청구되지 않습니다. 이중 결제가 확인되면 취소 처리해 드리겠습니다.',
  },
  {
    key: 'ticket',
    label: '티켓·입장',
    body: '모바일 티켓의 QR 코드를 공연장 입구에서 보여 주시면 입장하실 수 있습니다. 티켓은 마이페이지 > 티켓에서 확인하실 수 있습니다.',
  },
];

// 맺음말 (답변 끝에 한 번만 들어감)
export const ANSWER_CLOSING = '추가로 궁금하신 점이 있으면 언제든 문의해 주세요. 감사합니다.';

// 인사말 (닉네임이 없으면 "고객님")
export const answerGreeting = (nickname) =>
  `안녕하세요, ${nickname ? `${nickname}님` : '고객님'}. ticketOn 고객센터입니다.`;

/*
지금 답변(current)에 템플릿 문구(body)를 넣은 새 답변을 돌려준다
1) 비어 있으면      → 인사말 + 문구 + 맺음말
2) 맺음말로 끝나면  → 맺음말 바로 앞에 문구 추가 (맺음말은 맨 끝에 한 번만)
3) 그 밖(직접 쓴 글) → 맨 뒤에 문구만 이어 붙임
*/
export const insertTemplate = (current, body, nickname) => {
  const text = current.trimEnd();

  if (!text) {
    return `${answerGreeting(nickname)}\n\n${body}\n\n${ANSWER_CLOSING}`;
  }
  if (text.endsWith(ANSWER_CLOSING)) {
    const withoutClosing = text.slice(0, -ANSWER_CLOSING.length).trimEnd();
    return `${withoutClosing}\n\n${body}\n\n${ANSWER_CLOSING}`;
  }
  return `${text}\n\n${body}`;
};

/*
답변(current)에서 템플릿 문구(body)를 빼낸 새 답변을 돌려준다 (버튼을 다시 눌러 취소할 때)
- 문구를 빼고 생긴 빈 줄 3개 이상은 2개(문단 사이 한 줄)로 정리
- 빼고 나니 인사말 + 맺음말만 남으면 → 빈 칸으로 (아무것도 안 쓴 상태로 돌아감)
*/
export const removeTemplate = (current, body, nickname) => {
  const text = current
    .replace(body, '')              // 처음 나오는 한 곳만 지움
    .replace(/\n{3,}/g, '\n\n')     // 지운 자리에 남은 빈 줄 정리
    .trim();

  const onlyFrame = `${answerGreeting(nickname)}\n\n${ANSWER_CLOSING}`;
  return text === onlyFrame ? '' : text;
};

// 지금 답변에 이 템플릿 문구가 들어 있는지 (버튼 빨간색 표시 기준)
export const hasTemplate = (current, body) => current.includes(body);