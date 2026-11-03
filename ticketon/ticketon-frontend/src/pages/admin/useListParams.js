import { useMemo } from 'react';
import { useLocation, useSearchParams } from 'react-router-dom';

/*
 * 관리자 목록 화면의 "검색 조건 + 페이지"를 주소(쿼리스트링)에 저장하는 공용 훅
 * 예) /admin/performances?genre=뮤지컬&q=레미&page=3
 * (전체 설명은 파일 맨 위 주석 참고)
 */
export default function useListParams(defaults) {
  const [params, setParams] = useSearchParams();
  const location = useLocation();
  const keys = Object.keys(defaults);

  // 조건 값이 실제로 바뀔 때만 새 객체를 만든다 (useEffect 의존성으로 써도 불필요하게 다시 조회하지 않게)
  const values = keys.map((k) => params.get(k) ?? defaults[k]);
  const valuesKey = values.join('\u0001');
  const search = useMemo(
    () => Object.fromEntries(keys.map((k, i) => [k, values[i]])),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [valuesKey]
  );

  const rawPage = Number(params.get('page'));
  const page = Number.isInteger(rawPage) && rawPage > 1 ? rawPage - 1 : 0;   // 이상한 값이면 1페이지

  // 바꿀 값만 넘긴다. { page: n } 은 0부터 시작하는 번호
  const update = (changes) => {
    setParams((prev) => {
      const next = new URLSearchParams(prev);
      Object.entries(changes).forEach(([key, value]) => {
        if (key === 'page') {
          if (value > 0) next.set('page', String(value + 1));
          else next.delete('page');
          return;
        }
        if (value == null || value === '' || value === defaults[key]) next.delete(key);
        else next.set(key, String(value));
      });
      return next;
    }, { replace: true });
  };

  // 지금 목록 주소에 값 몇 개를 더한 주소 (예: 예매 상세를 연 채로 돌아오기 → urlWith({ bookingId: 83 }))
  const urlWith = (extra) => {
    const next = new URLSearchParams(location.search);
    Object.entries(extra).forEach(([k, v]) => (v == null || v === '' ? next.delete(k) : next.set(k, String(v))));
    const query = next.toString();
    return location.pathname + (query ? `?${query}` : '');
  };

  return { search, page, update, listUrl: location.pathname + location.search, urlWith };
}