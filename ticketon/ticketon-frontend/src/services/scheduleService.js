
import axiosInstance from '../api/axiosInstance';

const scheduleService = {
  // 공연 회차 목록 조회
  getSchedules: async (performanceId, startAt, endAt) => {
    const response = await axiosInstance.get(
      `/performances/${performanceId}/schedules`,
      {
        params: {
          startAt,
          endAt,
        },
      }
    );

    return response.data;
  },
};

export default scheduleService;
