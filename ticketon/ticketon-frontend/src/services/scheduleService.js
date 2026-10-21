import axiosInstance from '../api/axiosInstance';

export const scheduleService = {
  // 특정 공연의 기간 내 회차 목록 조회
  getSchedules: async (performanceId, from, to) => {
    const response = await axiosInstance.get(`/performances/${performanceId}/schedules`, {
      params: { from, to },
    });
    return response.data;
  },
};