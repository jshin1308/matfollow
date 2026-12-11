package com.matfollow.operation.persistence;

import org.jspecify.annotations.Nullable;

/**
 * 대시보드 숫자(설계 문서 "관리자 화면", FR-ADMIN-23). 비율은 분모가 0이면 null.
 *
 * @param closureOverdue 폐업 후보 중 3일이 넘도록 확인하지 않은 곳(SLO: 3영업일 안 확인)
 * @param newVideoOnTime 최근 28일 첫 공개한 영상 중 게시일부터 48시간 안에 공개한 비율(SLO 90%)
 * @param staleRatio 공개 근거가 있는 가게 중 마지막 확인이 180일 넘은 비율
 * @param inquiryOnTime 최근 28일 처리를 마친 문의 중 기한 안에 마친 비율(SLO 90%)
 * @param actionRatio 최근 28일 가게 페이지 조회 대비 길찾기·예약 클릭 비율(성공 지표)
 */
public record DashboardRow(
    int intakeWaiting,
    int overdueInquiries,
    int overduePrivacy,
    int closureCandidates,
    int closureOverdue,
    int licenseCandidates,
    int staleVerifications,
    int brokenLinks,
    int failedJobs,
    int failedMails,
    @Nullable Double newVideoOnTime,
    @Nullable Double staleRatio,
    @Nullable Double inquiryOnTime,
    int placeViews28d,
    int actionClicks28d,
    @Nullable Double actionRatio) {}
