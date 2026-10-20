import { request } from '../api/axiosInstance';
export const getSeats = (scheduleId) => request(`/schedules/${scheduleId}/seats`);
