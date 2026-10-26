import { api } from '../api/api';

// 고객센터 FAQ 목록
export const getFaqs = async () => {
  const { data } = await api.get('/faqs');
  return data.data;
};

// 1:1 문의
export const createInquiry = async (inquiry) => {
    const { data } = await api.post('/inquiries', inquiry);
    return data.data;
};

// 내 문의 목록
export const getMyInquiries = async () => {
    const { data } = await api.get('/inquiries');
    return data.data;
}

// 공지사항 목록 (로그인 불필요, 상단 고정 먼저 → 최신순)
export const getNotices = async ({ page = 0, size = 10 } = {}) => {
  const { data } = await api.get('/notices', { params: { page, size } });
  return data.data; // { content: [...], page: { ... } }
};

// 공지사항 상세 (볼 때마다 조회수 +1)
export const getNotice = async (id) => {
  const { data } = await api.get(`/notices/${id}`);
  return data.data;
};