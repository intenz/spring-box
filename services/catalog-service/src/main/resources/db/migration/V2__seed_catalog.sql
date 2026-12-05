-- Seed Segments
INSERT INTO segments (id, name, slug, sort_order) VALUES
    ('11111111-1111-1111-1111-111111111101', 'Електроніка', 'electronics', 1),
    ('11111111-1111-1111-1111-111111111102', 'Побутова техніка', 'appliances', 2),
    ('11111111-1111-1111-1111-111111111103', 'Спорт і захоплення', 'sports', 3);

-- Seed Categories
INSERT INTO categories (id, segment_id, name, slug, sort_order) VALUES
    ('22222222-2222-2222-2222-222222222201', '11111111-1111-1111-1111-111111111101', 'Ноутбуки та комп''ютери', 'laptops', 1),
    ('22222222-2222-2222-2222-222222222202', '11111111-1111-1111-1111-111111111101', 'Смартфони та гаджети', 'smartphones', 2),
    ('22222222-2222-2222-2222-222222222203', '11111111-1111-1111-1111-111111111102', 'Кавомашини', 'coffee-machines', 1),
    ('22222222-2222-2222-2222-222222222204', '11111111-1111-1111-1111-111111111103', 'Велосипеди', 'bicycles', 1);

-- Seed Sample Products
INSERT INTO products (id, seller_sub, category_id, title, slug, description, price, currency, stock_quantity, attributes_json, status) VALUES
    ('33333333-3333-3333-3333-333333333301', 'seed-seller-1', '22222222-2222-2222-2222-222222222201',
     'Ноутбук MacBook Pro 14" M4 Pro 24GB/512GB Space Black', 'macbook-pro-14-m4-pro',
     'Потужний ультрабук для розробки, дизайну та роботи з AI. Дисплей Liquid Retina XDR 120 Гц, до 22 годин автономності.',
     89999.00, 'UAH', 12,
     '{"Процесор":"Apple M4 Pro","ОЗП":"24 ГБ","Накопичувач":"512 ГБ SSD","Екран":"14.2\" Liquid Retina XDR"}', 'ACTIVE'),
    ('33333333-3333-3333-3333-333333333302', 'seed-seller-1', '22222222-2222-2222-2222-222222222202',
     'Смартфон Samsung Galaxy S25 Ultra 12/256GB Titanium', 'samsung-galaxy-s25-ultra',
     'Флагманський смартфон із камерою 200 Мп, титановою рамкою та вбудованим стилусом S Pen.',
     54999.00, 'UAH', 25,
     '{"Екран":"6.8\" Dynamic AMOLED 2X","Пам''ять":"256 ГБ","Камера":"200 Мп + 50 Мп","Акумулятор":"5000 мАг"}', 'ACTIVE'),
    ('33333333-3333-3333-3333-333333333303', 'seed-seller-2', '22222222-2222-2222-2222-222222222203',
     'Кавомашина DeLonghi Magnifica Evo ECAM290.81.TB', 'delonghi-magnifica-evo',
     'Автоматична кавомашина для дому та офісу з системою LatteCrema та вбудованою кавомолкою.',
     21499.00, 'UAH', 8,
     '{"Тиск":"15 бар","Тип кави":"Зернова / мелена","Капучинатор":"Автоматичний LatteCrema"}', 'ACTIVE'),
    ('33333333-3333-3333-3333-333333333304', 'seed-seller-2', '22222222-2222-2222-2222-222222222204',
     'Гравійний велосипед Cannondale Topstone 2 28" Olive', 'cannondale-topstone-2',
     'Легка алюмінієва рама з карбоновою вилкою та трансмісією Shimano GRX для асфальту й бездоріжжя.',
     42900.00, 'UAH', 5,
     '{"Рама":"Алюміній SmartForm C2","Колеса":"28\"","Гальма":"Дискові гідравлічні","Трансмісія":"Shimano GRX 400"}', 'ACTIVE');

-- Seed Multiple Gallery Photos per Product
INSERT INTO product_media (id, product_id, s3_key, url, media_type, is_main, sort_order) VALUES
    ('44444444-4444-4444-4444-444444444401', '33333333-3333-3333-3333-333333333301', 'seed/macbook-1.jpg', 'https://images.unsplash.com/photo-1517336714731-489689fd1ca8?auto=format&fit=crop&w=900&q=80', 'IMAGE', TRUE, 0),
    ('44444444-4444-4444-4444-444444444402', '33333333-3333-3333-3333-333333333301', 'seed/macbook-2.jpg', 'https://images.unsplash.com/photo-1611186871348-b1ce696e52c9?auto=format&fit=crop&w=900&q=80', 'IMAGE', FALSE, 1),
    ('44444444-4444-4444-4444-444444444403', '33333333-3333-3333-3333-333333333301', 'seed/macbook-3.jpg', 'https://images.unsplash.com/photo-1541807084-5c52b6b3adef?auto=format&fit=crop&w=900&q=80', 'IMAGE', FALSE, 2),

    ('44444444-4444-4444-4444-444444444404', '33333333-3333-3333-3333-333333333302', 'seed/phone-1.jpg', 'https://images.unsplash.com/photo-1610945415295-d9bbf067e59c?auto=format&fit=crop&w=900&q=80', 'IMAGE', TRUE, 0),
    ('44444444-4444-4444-4444-444444444405', '33333333-3333-3333-3333-333333333302', 'seed/phone-2.jpg', 'https://images.unsplash.com/photo-1511707171634-5f897ff02aa9?auto=format&fit=crop&w=900&q=80', 'IMAGE', FALSE, 1),

    ('44444444-4444-4444-4444-444444444406', '33333333-3333-3333-3333-333333333303', 'seed/coffee-1.jpg', 'https://images.unsplash.com/photo-1517668808822-9ebb02f2a0e6?auto=format&fit=crop&w=900&q=80', 'IMAGE', TRUE, 0),
    ('44444444-4444-4444-4444-444444444407', '33333333-3333-3333-3333-333333333303', 'seed/coffee-2.jpg', 'https://images.unsplash.com/photo-1509042239860-f550ce710b93?auto=format&fit=crop&w=900&q=80', 'IMAGE', FALSE, 1),

    ('44444444-4444-4444-4444-444444444408', '33333333-3333-3333-3333-333333333304', 'seed/bike-1.jpg', 'https://images.unsplash.com/photo-1485965120184-e220f721d03e?auto=format&fit=crop&w=900&q=80', 'IMAGE', TRUE, 0),
    ('44444444-4444-4444-4444-444444444409', '33333333-3333-3333-3333-333333333304', 'seed/bike-2.jpg', 'https://images.unsplash.com/photo-1532298229144-0ec0c57515c7?auto=format&fit=crop&w=900&q=80', 'IMAGE', FALSE, 1);
