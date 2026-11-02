
import { api } from '../api/api';

const BASE_URL = '/wishlist';

export const wishlistService = {
  // 찜 등록
  async addWishlist(mt20id) {
    const response = await api.post(
      `${BASE_URL}/${encodeURIComponent(mt20id)}`
    );
    return response.data;
  },

  // 찜 해제
  async removeWishlist(mt20id) {
    const response = await api.delete(
      `${BASE_URL}/${encodeURIComponent(mt20id)}`
    );
    return response.data;
  },

  // 찜 목록 조회
  async getWishlist() {
    const response = await api.get(BASE_URL);
    return response.data;
  },

  // 특정 공연 찜 여부 확인
  async isWished(mt20id) {
    const response = await api.get(
      `${BASE_URL}/${encodeURIComponent(mt20id)}/check`
    );
    return response.data;
  },
};

export default wishlistService;
