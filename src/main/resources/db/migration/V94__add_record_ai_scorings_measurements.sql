-- COACH-002 AI 스코어링 결과에 앱 화면용 측정값(완등 시간·동작 수 등)을 함께 저장한다. COMPLETED 결과에만 채워진다.
ALTER TABLE record_ai_scorings
    ADD COLUMN measurements JSON NULL AFTER ai_score;
