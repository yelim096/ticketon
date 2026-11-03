import { api } from '../api/api';

// ==== 회원 알림 (종 아이콘) ====
// 목록 → { content: [{ id, type, title, message, link, read, createdAt }], page: { size, number, totalElements, totalPages } }
export const getNotifications = async ({ page = 0, size = 10 } = {}) => {
  const { data } = await api.get('/notifications', { params: { page, size } });
  return data.data;
};

// 안 읽은 개수 → 숫자
export const getUnreadNotificationCount = async () => {
  const { data } = await api.get('/notifications/unread-count');
  return data.data?.count ?? 0;
};

// 한 건 읽음
export const readNotification = async (id) => {
  await api.patch(`/notifications/${id}/read`);
};

// 모두 읽음 → 바뀐 개수
export const readAllNotifications = async () => {
  const { data } = await api.patch('/notifications/read-all');
  return data.data?.updated ?? 0;
};

// ==== 곧 시작하는 선호 장르 공연 팝업 (왼쪽 아래) ====
// 안 읽은 선호 장르 알림 (최신 4건) → [{ id, type, title, message, link, read, createdAt }]
// 서버가 이 요청을 받을 때 알림을 새로 만들기도 하므로, 동시에 두 번 부르면(개발 모드 StrictMode 등)
// 요청 하나를 같이 쓴다 → 같은 알림이 두 번 만들어지는 것을 막음
let genreOpeningsRequest = null;
export const getGenreOpenings = () => {
  if (!genreOpeningsRequest) {
    genreOpeningsRequest = api
      .get('/notifications/genre-openings')
      .then(({ data }) => data.data ?? [])
      .finally(() => {
        genreOpeningsRequest = null;
      });
  }
  return genreOpeningsRequest;
};

// 팝업 모두 닫기 (한 건 닫기는 readNotification(id) 그대로 사용)
export const closeGenreOpenings = async () => {
  await api.patch('/notifications/genre-openings/read-all');
};