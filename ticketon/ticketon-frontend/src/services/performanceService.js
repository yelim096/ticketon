import axiosInstance from '../api/axiosInstance';

export const performanceService = {
  // 공연 목록 조회 (검색, 장르 필터, 정렬, 페이징)
  getPerformances: async (params) => {
    const response = await axiosInstance.get('/performances', { params });
    return response.data;
  },

  // 장르별 랭킹 조회
  getRankings: async (genre) => {
    const response = await axiosInstance.get('/performances/ranking', { params: { genre } });
    return response.data;
  },

  // 공연 상세 정보 조회
  getPerformanceDetail: async (id) => {
    const response = await axiosInstance.get(`/performances/${id}`);
    return response.data;
  },

  // 공연장 정보 조회
  getVenueDetail: async (venueId) => {
    const response = await axiosInstance.get(`/venues/${venueId}`);
    return response.data;
  },
};