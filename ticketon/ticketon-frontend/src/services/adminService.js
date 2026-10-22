import axiosInstance from '../api/axiosInstance';   
import { api } from '../api/api';

//==== FAQ관리 ====
//전체목록(숨김포함)
export const getAdminFaqs = async () => {
    const { data } = await api.get('/admin/faqs');
    return data.data;
};

//등록
export const createFaq = async (faq) => {
    const { data } = await api.post('/admin/faqs', faq);
    return data.data;
};

//수정
export const updateFaq = async (id, faq) => {
    await api.put(`/admin/faqs/${id}`, faq);
};

// 숨김처리
export const hideFaq = async(id) => {
    await api.patch(`/admin/faqs/${id}/hide`);
};

//다시 노출
export const showFaq = async(id) => {
    await api.patch(`/admin/faqs/${id}/show`);
};

// ==== 1:1 문의 관리 ====
export const getAdminInquiries = async ({ status = '', page = 0, size = 10 } = {}) => {
  const params = { page, size };
  if (status) params.status = status;
  const { data } = await api.get('/admin/inquiries', { params });
  return data.data; // { content: [...], page: { size, number, totalElements, totalPages } }
};

// 답변 등록 및 수정
export const answerInquiry = async(id, answer) => {
    await api.put(`/admin/inquiries/${id}/answer`, { answer });
}

//==== 대시보드 ====
// 대시보드 요약
export const getDashboard = async () => {
  const { data } = await api.get('/admin/dashboard');
  return data.data;
};

// ===== 공연 관리 =====
// 공연 목록 
export const getAdminPerformances = async ({ genre = '', q = '', page = 0, size = 10 } = {}) => {
  const { data } = await api.get('/admin/performances', { params: { genre, q, page, size } });
  return data.data; // { content: [...], page: { ... } }
};

// 공연 상세 
export const getAdminPerformance = async (id) => {
  const { data } = await api.get(`/admin/performances/${id}`);
  return data.data;
};