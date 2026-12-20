CREATE TABLE orders (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    published_on DATE NOT NULL,
    is_new BOOLEAN NOT NULL DEFAULT FALSE,
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    city VARCHAR(100) NULL,
    work_mode ENUM('REMOTE', 'ON_SITE') NOT NULL,
    payout INT UNSIGNED NULL,
    latitude DECIMAL(8, 6) NULL,
    longitude DECIMAL(9, 6) NULL,
    search_keywords VARCHAR(255) NOT NULL DEFAULT '',
    image MEDIUMBLOB NULL,
    CHECK (payout <= 2147483647),
    CHECK ((latitude IS NULL AND longitude IS NULL) OR
           (latitude IS NOT NULL AND longitude IS NOT NULL AND
            latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180))
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

INSERT INTO orders (id, published_on, is_new, title, description, city, work_mode,
                    payout, latitude, longitude, search_keywords)
VALUES
    (1, '2026-11-19', TRUE, 'Графический дизайн',
     'Создание иллюстраций для настольной игры · Количество: 14 шт · Изображения: 2D · Разовая задача или временный проект',
     'Витебск', 'REMOTE', 300, 55.1904, 30.2049, 'графический дизайн иллюстрации 300 витебск дистанционно'),
    (2, '2026-11-18', FALSE, 'Дизайнер для проекта',
     'Нужно подготовить макеты и иллюстрации. Удалённая работа · Минск',
     'Минск', 'REMOTE', NULL, 53.9184, 27.5676, 'дизайнер проект макеты иллюстрации минск удалённая работа'),
    (3, '2026-11-17', FALSE, 'Нужен электрик',
     'Заменить розетки и проверить проводку в квартире. Материалы уже куплены.',
     'Гомель', 'ON_SITE', 450, 52.4345, 30.9754, 'ремонт квартиры электрика розетки гомель 450 br'),
    (4, '2026-11-16', FALSE, 'Перевести текст',
     'Нужен перевод инструкции с английского на русский, около 6 страниц.',
     'Минск', 'REMOTE', 80, NULL, NULL, 'перевод текста английский русский 80 br удалённо'),
    (5, '2026-11-15', FALSE, 'Починить кран',
     'Подтекает кухонный кран, нужна диагностика и небольшой ремонт.',
     'Минск', 'ON_SITE', 120, 53.8919, 27.5435, 'сантехник кран течь минск 120 br'),
    (6, '2026-11-14', FALSE, 'Семейная фотосессия',
     'Ищем фотографа на прогулочную съёмку в выходной день, около двух часов.',
     'Брест', 'ON_SITE', 200, 52.0976, 23.7341, 'фотограф семейная фотосессия брест 200 br');
