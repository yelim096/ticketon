import { request } from '../api/axiosInstance';
export const getSchedules = (performanceId) => request(`/performances/${performanceId}/schedules`);
