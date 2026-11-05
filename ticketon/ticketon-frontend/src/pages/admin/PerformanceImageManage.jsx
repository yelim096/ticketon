import { useState } from 'react';
import {
    uploadAdminPerformanceImage,
    addAdminPerformanceImageUrl,
    deleteAdminPerformanceImage,
    updateAdminPerformanceImageOrder,
} from '../../services/adminService';
import { errorText } from '../../api/api';

export default function PerformanceImageManage({ detail, onRefresh }) {
    const [posterUrl, setPosterUrl] = useState('');
    const [introUrl, setIntroUrl] = useState('');
    const [saving, setSaving] = useState(false);

    const images = detail?.images ?? [];

    const poster = images.find(
        (image) => image.imageType?.toUpperCase() === 'POSTER'
    );

    const introImages = images
        .filter((image) => image.imageType?.toUpperCase() === 'INTRO')
        .sort((a, b) => {
            const orderDiff = (a.displayOrder ?? 0) - (b.displayOrder ?? 0);
            return orderDiff !== 0 ? orderDiff : a.imageId - b.imageId;
        });

    const isValidImageUrl = (value) => {
        try {
            const url = new URL(value);
            return url.protocol === 'http:' || url.protocol === 'https:';
        } catch {
            return false;
        }
    };

    const handleUpload = async (imageType, event) => {
        const file = event.target.files?.[0];
        if (!file) return;

        if (saving) {
            event.target.value = '';
            return;
        }

        try {
            setSaving(true);

            await uploadAdminPerformanceImage(
                detail.performanceId,
                imageType,
                file
            );

            await onRefresh();

            alert(
                imageType === 'POSTER'
                    ? '포스터가 등록되었습니다.'
                    : '공연 개요 이미지가 추가되었습니다.'
            );
        } catch (error) {
            alert('이미지 업로드에 실패했습니다. ' + errorText(error));
        } finally {
            setSaving(false);
            event.target.value = '';
        }
    };

    const handleAddUrl = async (imageType) => {
        const imageUrl = (
            imageType === 'POSTER' ? posterUrl : introUrl
        ).trim();

        if (!imageUrl) {
            alert('이미지 주소를 입력해 주세요.');
            return;
        }

        if (!isValidImageUrl(imageUrl)) {
            alert('http 또는 https로 시작하는 올바른 이미지 주소를 입력해 주세요.');
            return;
        }

        if (saving) return;

        try {
            setSaving(true);

            await addAdminPerformanceImageUrl(
                detail.performanceId,
                imageType,
                imageUrl
            );

            if (imageType === 'POSTER') {
                setPosterUrl('');
            } else {
                setIntroUrl('');
            }

            await onRefresh();

            alert(
                imageType === 'POSTER'
                    ? '포스터가 등록되었습니다.'
                    : '공연 개요 이미지가 추가되었습니다.'
            );
        } catch (error) {
            alert('이미지 주소 등록에 실패했습니다. ' + errorText(error));
        } finally {
            setSaving(false);
        }
    };

    const handleDelete = async (image) => {
        if (saving) return;

        const imageType = image.imageType?.toUpperCase();
        const message =
            imageType === 'POSTER'
                ? '현재 포스터를 삭제할까요?'
                : '이 공연 개요 이미지를 삭제할까요?';

        if (!window.confirm(message)) return;

        try {
            setSaving(true);

            await deleteAdminPerformanceImage(
                detail.performanceId,
                image.imageId
            );

            await onRefresh();

            alert('이미지가 삭제되었습니다.');
        } catch (error) {
            alert('이미지 삭제에 실패했습니다. ' + errorText(error));
        } finally {
            setSaving(false);
        }
    };

    const handleMove = async (index, direction) => {
        if (saving) return;

        const targetIndex = index + direction;

        if (targetIndex < 0 || targetIndex >= introImages.length) return;

        const currentImage = introImages[index];
        const targetImage = introImages[targetIndex];

        const currentOrder = currentImage.displayOrder ?? index + 1;
        const targetOrder = targetImage.displayOrder ?? targetIndex + 1;

        try {
            setSaving(true);

            await updateAdminPerformanceImageOrder(
                detail.performanceId,
                currentImage.imageId,
                targetOrder
            );

            await updateAdminPerformanceImageOrder(
                detail.performanceId,
                targetImage.imageId,
                currentOrder
            );

            await onRefresh();
        } catch (error) {
            alert('이미지 순서 변경에 실패했습니다. ' + errorText(error));

            try {
                await onRefresh();
            } catch {
                // 원래 오류 메시지를 유지
            }
        } finally {
            setSaving(false);
        }
    };

    return (
        <div className="perf-image-manage">
            {/* POSTER */}
            <section className="perf-image-section">
                <div className="perf-image-heading">
                    <h4>포스터 이미지 (POSTER)</h4>
                    <span>1장</span>
                </div>

                {poster ? (
                    <div className="perf-image-item perf-poster-item">
                        <img
                            src={poster.imageUrl}
                            alt={`${detail.title} 포스터`}
                        />

                        <div className="perf-image-info">
                            <span>현재 포스터</span>
                            <span
                                className="perf-image-url"
                                title={poster.imageUrl}
                            >
                                {poster.imageUrl}
                            </span>

                            <button
                                type="button"
                                className="admin-btn perf-image-delete"
                                onClick={() => handleDelete(poster)}
                                disabled={saving}
                            >
                                삭제
                            </button>
                        </div>
                    </div>
                ) : (
                    <p className="admin-message">
                        등록된 포스터가 없습니다.
                    </p>
                )}

                <div className="perf-image-controls">
                    <label className="admin-field">
                        포스터 파일 업로드
                        <input
                            type="file"
                            accept="image/jpeg,image/png,image/gif,image/webp"
                            onChange={(event) => handleUpload('POSTER', event)}
                            disabled={saving}
                        />
                    </label>

                    <div className="perf-image-url-form">
                        <label className="admin-field">
                            포스터 외부 URL
                            <input
                                type="url"
                                value={posterUrl}
                                onChange={(event) => setPosterUrl(event.target.value)}
                                placeholder="https://..."
                                maxLength={1000}
                                disabled={saving}
                            />
                        </label>

                        <button
                            type="button"
                            className="admin-btn admin-btn-primary"
                            onClick={() => handleAddUrl('POSTER')}
                            disabled={saving}
                        >
                            URL 등록
                        </button>
                    </div>
                </div>
            </section>

            {/* INTRO */}
            <section className="perf-image-section">
                <div className="perf-image-heading">
                    <h4>공연 개요 이미지 (INTRO)</h4>
                    <span>{introImages.length}장</span>
                </div>

                {introImages.length === 0 ? (
                    <p className="admin-message">
                        등록된 개요 이미지가 없습니다.
                    </p>
                ) : (
                    <ul className="admin-image-list perf-intro-image-list">
                        {introImages.map((image, index) => (
                            <li key={image.imageId}>
                                <img
                                    src={image.imageUrl}
                                    alt={`${detail.title} 개요 이미지 ${index + 1}`}
                                />

                                <div className="perf-image-info">
                                    <span>
                                        순서 {image.displayOrder ?? index + 1}
                                    </span>

                                    <span
                                        className="perf-image-url"
                                        title={image.imageUrl}
                                    >
                                        {image.imageUrl}
                                    </span>

                                    <div className="perf-image-actions">
                                        <button
                                            type="button"
                                            className="admin-btn"
                                            onClick={() => handleMove(index, -1)}
                                            disabled={saving || index === 0}
                                            aria-label="이미지 위로 이동"
                                        >
                                            ↑
                                        </button>

                                        <button
                                            type="button"
                                            className="admin-btn"
                                            onClick={() => handleMove(index, 1)}
                                            disabled={
                                                saving ||
                                                index === introImages.length - 1
                                            }
                                            aria-label="이미지 아래로 이동"
                                        >
                                            ↓
                                        </button>

                                        <button
                                            type="button"
                                            className="admin-btn perf-image-delete"
                                            onClick={() => handleDelete(image)}
                                            disabled={saving}
                                        >
                                            삭제
                                        </button>
                                    </div>
                                </div>
                            </li>
                        ))}
                    </ul>
                )}

                <div className="perf-image-controls">
                    <label className="admin-field">
                        개요 이미지 파일 추가
                        <input
                            type="file"
                            accept="image/jpeg,image/png,image/gif,image/webp"
                            onChange={(event) => handleUpload('INTRO', event)}
                            disabled={saving}
                        />
                    </label>

                    <div className="perf-image-url-form">
                        <label className="admin-field">
                            개요 이미지 외부 URL
                            <input
                                type="url"
                                value={introUrl}
                                onChange={(event) => setIntroUrl(event.target.value)}
                                placeholder="https://..."
                                maxLength={1000}
                                disabled={saving}
                            />
                        </label>

                        <button
                            type="button"
                            className="admin-btn admin-btn-primary"
                            onClick={() => handleAddUrl('INTRO')}
                            disabled={saving}
                        >
                            URL 추가
                        </button>
                    </div>
                </div>
            </section>

            {saving && (
                <p className="admin-form-help">
                    이미지를 처리하고 있습니다...
                </p>
            )}
        </div>
    );
}