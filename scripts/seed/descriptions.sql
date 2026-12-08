-- 이미 등록된 책에 소개를 채우는 SQL (TiDB Cloud 콘솔에서 실행)
-- 서버를 새 버전으로 배포한 뒤(컬럼이 자동 생성된 뒤) 실행하세요.
UPDATE easybook.book_entity SET description = '1941년에 쓴 윤동주의 대표 시입니다. 부끄럼 없이 살고 싶다는 바람과, 어두운 시대를 살며 느낀 괴로움을 맑은 언어로 담았습니다.' WHERE title = '서시';
UPDATE easybook.book_entity SET description = '김소월이 1922년 발표한 시입니다. 사랑하는 이를 보내면서도 눈물을 참고 축복하겠다는 이별의 정서가 담겨 있습니다.' WHERE title = '진달래꽃';
UPDATE easybook.book_entity SET description = '이육사가 1939년 발표한 시입니다. 청포도가 익어 가는 고향의 풍경과, 오랫동안 기다린 손님을 맞이하려는 설렘을 노래합니다.' WHERE title = '청포도';
UPDATE easybook.book_entity SET description = '김영랑이 1934년 발표한 시입니다. 모란이 피는 순간을 기다리는 마음과, 꽃이 지고 난 뒤의 슬픔을 함께 보여 줍니다.' WHERE title = '모란이 피기까지는';
UPDATE easybook.book_entity SET description = '이상화가 1926년 발표한 시입니다. 나라를 잃은 현실 속에서도 봄이 오기를 바라는 마음과 저항 의식을 담았습니다.' WHERE title = '빼앗긴 들에도 봄은 오는가';
UPDATE easybook.book_entity SET description = '김유정이 1936년 발표한 단편소설입니다. 시골 소년과 마름집 딸 점순이 사이의 풋풋한 갈등을 해학적으로 그렸습니다.' WHERE title = '동백꽃';
UPDATE easybook.book_entity SET description = '현진건이 1925년 발표한 단편소설입니다. 엄격한 여학교 기숙사 사감의 숨겨진 모습을 통해 위선을 풍자합니다.' WHERE title = 'B사감과 러브레터';
UPDATE easybook.book_entity SET description = '김유정이 1935년 발표한 단편소설입니다. 데릴사위로 들어온 ‘나’와 혼례를 미루는 장인의 실랑이를 익살스럽게 담았습니다. 앞부분 8쪽을 실었습니다.' WHERE title = '봄·봄 (발췌)';
UPDATE easybook.book_entity SET description = '이상이 1936년 발표한 단편소설입니다. 무기력한 ‘나’와 아내의 기묘한 생활을 통해 근대인의 자의식을 그렸습니다. 앞부분 8쪽을 실었습니다.' WHERE title = '날개 (발췌)';
UPDATE easybook.book_entity SET description = '이효석이 1936년 발표한 단편소설입니다. 달밤의 메밀밭을 배경으로 장돌뱅이 허 생원의 지난 사연이 펼쳐집니다. 앞부분 8쪽을 실었습니다.' WHERE title = '메밀꽃 필 무렵 (발췌)';
UPDATE easybook.book_entity SET description = '신채호가 1923년 의열단을 위해 쓴 선언문입니다. 일제의 지배에 맞서 민중이 직접 나서는 혁명을 주장한 글로, 한자어가 많은 논설체입니다. 앞부분 8쪽을 실었습니다.' WHERE title = '조선혁명선언 (발췌)';
UPDATE easybook.book_entity SET description = '채만식이 1934년 발표한 단편소설입니다. 일자리를 구하지 못하는 식민지 지식인의 처지를 풍자적으로 그렸습니다. 앞부분 8쪽을 실었습니다.' WHERE title = '레디메이드 인생 (발췌)';
UPDATE easybook.book_entity SET description = '김구가 1947년 『백범일지』 끝에 덧붙인 글입니다. 자주독립과 문화가 강한 나라에 대한 바람을 밝혔습니다. 앞부분 8쪽을 실었습니다.' WHERE title = '나의 소원 (발췌)';
