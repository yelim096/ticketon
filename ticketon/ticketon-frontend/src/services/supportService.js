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