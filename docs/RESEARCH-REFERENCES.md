# 연구 출처 및 근거 모음 — CB 셔틀런 헬퍼
> 앱 내 모든 알고리즘/수치의 학술적 근거 정리

## 센서 + 보행 분석

| 알고리즘 | 근거 | 출처 | 신뢰도 |
|---------|------|------|--------|
| 경골 충격 >8g 경고 | 반복 충격과 경골 피로골절 상관 | Davis et al., Br J Sports Med, 2016 | ●●●○○ 참고 |
| 좌우 비대칭 >15% | 비대칭과 부상 위험 상관 | Meardon et al., 2020 | ●●●○○ 참고 |
| GCT 드리프트 >10% | 신경근 피로 지표 | 보행 분석 일반 문헌 | ●●○○○ 2차 인용 |
| 스텝 CV >8% | 보행 불안정 지표 | 보행 분석 일반 문헌 | ●●○○○ 2차 인용 |
| 턴 감속 >2σ | ACL 위험 증가 | Hewett et al., 2005 | ●●●●○ 검증 |
| 손목→경골 보정 ×2.5 | 손목 가속도와 경골 가속도 비율 | Nedergaard et al., 2017 | ●●●○○ 참고 |
| 손목 센서 GCT 검증 부족 | 131개 연구 중 10% 미만 손목 검증 | Sports Medicine 2022 체계적 리뷰 | ●●●●○ 검증 |
| 보정팩터 1.8~3.5 범위 | 속도/착용위치별 변동 | Dos'Santos et al., Sports Med, 2018 | ●●●○○ 참고 |

## 심혈관 + 체력 측정

| 알고리즘 | 공식 | 출처 | 신뢰도 |
|---------|------|------|--------|
| VO2max 추정 | Leger 공식 (1988) | Leger et al., J Sports Sci, 1988 | ●●●●● 공식 |
| TRIMP | Duration × HR intensity coefficient | Banister, 1991 | ●●●●● 공식 |
| EPOC | Decay 0.995/sec, Swain %VO2max | Firstbeat Technologies; Swain et al. | ●●●○○ 참고 |
| Running Power | weight × speed × 0.98 J/(kg·m) | 물리학 기반 근사 | ●●○○○ 2차 인용 |
| Calories | Keytel et al. (2005) HR-based | Keytel et al., J Sports Sci, 2005 | ●●●●○ 검증 |
| HR Zone 5구간 | %maxHR 기반 | ACSM 가이드라인 | ●●●●● 공식 |
| 고도 보정 +6.3%/1000m | 고도에 따른 VO2max 감소 | Wehrlin & Hallén, 2006 | ●●●●○ 검증 |

## 부상 예방 + 피로도

| 알고리즘 | 근거 | 출처 | 신뢰도 |
|---------|------|------|--------|
| CBFI (복합 피로도) | GRF 정규화 + TRIMP + 컨디션 복합 | 자체 설계 (3개 출처 조합) | ●○○○○ 추정 |
| CBFI 기계적 부하 (가속도×체중) | GRF = mass × acceleration | Mullineaux et al., J Biomech, 2006 | ●●●●○ 검증 |
| ACWR (급성:만성 비율) | 7일/28일 비율, ≥1.5 위험 (OR 2.3~3.0) | Gabbett, Br J Sports Med, 2016 | ●●●●○ 검증 |
| ACWR 안전 구간 0.8~1.3 | 메타분석 | PMC 2021 ACWR 메타분석 | ●●●○○ 참고 |
| 감속 품질 A-D 등급 | σ 기반 등급화 (자체) + penultimate braking 원리 | Dos'Santos 2018 + 자체 설계 | ●○○○○ 추정 |
| 회복 HR 65% maxHR 목표 | 인터벌 재시작 기준 | ACSM HIIT 가이드라인 | ●●●●● 공식 |
| 회복 시간 2배 = 피로 | 원칙 유효, 정확한 비율 미발표 | TrainingPeaks + FITIV | ●●○○○ 2차 인용 |
| 실시간 진동 코칭 효과 | 기법 변경 1년+ 유지 | Nature Communications 2025 | ●●●●○ 검증 |

## 훈련 프로토콜

| 프로토콜 | 근거 | 출처 | 신뢰도 |
|---------|------|------|--------|
| Yo-Yo IR1 (10초 휴식) | 간헐 스포츠 체력 측정 표준 | Bangsbo 1994; Krustrup et al., Med Sci Sports Exerc, 2003 | ●●●●● 공식 |
| 반복 라운드 (한계-2 재시작) | 고정 간격 진행이 효과적 (+1.35레벨/5주) | MTN Tactical Institute mini-study | ●●●○○ 참고 |
| 풀 테스트 2-4주 1회 권장 | 과훈련 방지 | Buchheit, 2010; Fire Recruitment AU | ●●●○○ 참고 |
| 40m 셔틀 = 무산소 능력 | 20m(유산소)과 다른 능력 측정 | PMC 40m 신뢰도 연구 | ●●●○○ 참고 |
| 래더 6~8회/거리 | 점진적 기술 적응 | 일반 훈련 프로토콜 문헌 | ●●○○○ 2차 인용 |
| Alfredson 편심 프로토콜 | 3×15회, 하루 2회, 12주 = 아킬레스 골드스탠다드 | Alfredson; PMC 편심 훈련 리뷰 | ●●●●● 공식 |

## 점수 산정

| 항목 | 근거 | 출처 | 신뢰도 |
|------|------|------|--------|
| 소방공무원 체력시험 채점표 | 왕복오래달리기 규칙 제11조 별표 | 소방공무원 체력시험 규정 | ●●●●● 공식 |
| 연령대별 보정 | 50세 이상 감점 보정 | 동 규정 | ●●●●● 공식 |

## 신뢰도 범례

| 등급 | 표시 | 기준 |
|------|------|------|
| 공식 | ●●●●● | 법령/고시/국제표준 원문 직접 인용 |
| 검증 | ●●●●○ | 원문 직접 열람하여 수치 확인 |
| 참고 | ●●●○○ | 권위 있는 출처이나 직접 적용 기준 아님 |
| 2차 인용 | ●●○○○ | 원문 아닌 다른 문서에서 재인용 |
| 추정 | ●○○○○ | AI 해석/유추. 원문 미확인 |

## AI 라벨

```
⚠ Claude Opus 4.6 (2026-04-07)
  리서치 에이전트가 WebSearch로 수집한 2차 출처 기반.
  개별 논문 원문을 직접 열람하지는 않음.
  임상 적용 전 원문 확인 필요.
```

## 출처 URL

1. [Sports Medicine 2022 체계적 리뷰](https://link.springer.com/article/10.1007/s40279-022-01760-6)
2. [Van Hooren 2024 AJSM RCT](https://pmc.ncbi.nlm.nih.gov/articles/PMC10905988/)
3. [Nature 2025 실시간 진동 코칭](https://www.nature.com/articles/s41467-025-63644-3)
4. [Google Wear OS Hybrid Interface](https://android-developers.googleblog.com/2024/02/wear-os-hybrid-interface-boosting-power-and-performance.html)
5. [ACSM HIIT 가이드라인](https://journals.lww.com/acsm-healthfitness/fulltext/2013/05000/high_intensity_interval_training__efficient,.3.aspx)
6. [PMC ACWR 메타분석](https://pmc.ncbi.nlm.nih.gov/articles/PMC12487117/)
7. [GRF 정규화 (PubMed)](https://pubmed.ncbi.nlm.nih.gov/23348130/)
8. [Gabbett ACWR (PubMed)](https://pubmed.ncbi.nlm.nih.gov/26511006/)
9. [Catapult PlayerLoad (PMC)](https://pmc.ncbi.nlm.nih.gov/articles/PMC12833393/)
10. [Banister 모델 (fellrnr)](https://fellrnr.com/wiki/Modeling_Human_Performance)
11. [MTN Tactical 비프 연구](https://mtntactical.com/research/mini-study-fixed-interval-beep-test-progression-narrowly-beats-assessment-based-progression-for-beep-test-improvement/)
12. [QFES 비프 훈련 프로그램](https://www.fire.qld.gov.au/sites/default/files/2022-05/QFES-Beep-Test-Training-Program.pdf)
13. [PMC 편심 훈련 리뷰](https://pmc.ncbi.nlm.nih.gov/articles/PMC7739229/)
14. [PMC 40m 셔틀 신뢰도](https://pmc.ncbi.nlm.nih.gov/articles/PMC3737779/)
15. [Yo-Yo IR1 Protocol](https://www.scienceforsport.com/yo-yo-intermittent-recovery-test-level-1/)
16. [Dos'Santos 감속 훈련](https://sciofmultispeed.com/eccentric-strength-training-for-improving-horizontal-deceleration-ability/)
17. [GPS 정확도 PMC](https://pmc.ncbi.nlm.nih.gov/articles/PMC7381051/)
18. [셔틀런 기술 Heatrick](https://heatrick.com/2020/03/28/shuttle-run-technique-for-optimal-cardio-mas-training/)
