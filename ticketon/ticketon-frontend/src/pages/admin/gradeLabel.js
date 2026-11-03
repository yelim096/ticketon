/*
 * 좌석 등급 표시: 'VIP' → 'VIP석', 'R' → 'R석', '일반석' → '일반석' (이미 '석'으로 끝나면 그대로)
 * DB의 seat_grade 값이 공연마다 'VIP' 처럼 짧기도 하고 '일반석' 처럼 '석'까지 들어 있기도 해서
 * 화면에서 무조건 '석'을 붙이면 '일반석석' 이 된다
 */
export const gradeLabel = (grade) => {
  const text = String(grade ?? '').trim();
  if (!text) return '-';
  return text.endsWith('석') ? text : `${text}석`;
};