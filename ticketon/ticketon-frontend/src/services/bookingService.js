import { request } from '../api/axiosInstance';
export const getBookings = () => request('/bookings');
