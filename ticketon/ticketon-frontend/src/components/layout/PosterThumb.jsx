import { useState } from 'react';
import './PosterThumb.css';

/*
알림용 작은 공연 포스터
- 크기는 className 으로 정한다 (팝업·종 아이콘 목록에서 각자 지정)
- 주소가 없거나 이미지를 못 불러오면(깨진 링크) 회색 칸으로 대신
- 장식용 이미지라 alt="" (내용은 옆 글자가 이미 설명함)
*/
export default function PosterThumb({ src, className = '' }) {
  const [broken, setBroken] = useState(false);

  if (!src || broken) {
    return <span className={`poster-thumb is-empty ${className}`} aria-hidden="true" />;
  }
  return (
    <img
      className={`poster-thumb ${className}`}
      src={src}
      alt=""
      loading="lazy"
      onError={() => setBroken(true)}
    />
  );
}