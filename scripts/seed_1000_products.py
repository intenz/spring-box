#!/usr/bin/env python3
"""
Idempotent bulk seeder for Spring Box:
- 12 distinct SELLER users in auth_db
- 1000+ realistic products across all 25 active categories in catalog_db
- Category-matched descriptions, JSON attributes, and reliable image URLs
"""

import json
import os
import random
import subprocess
import uuid

random.seed(42)

SELLERS = [
    ("seed-seller-01", "techstore@springbox.dev", "TechStore UA"),
    ("seed-seller-02", "gadgethub@springbox.dev", "GadgetHub"),
    ("seed-seller-03", "applezone@springbox.dev", "AppleZone"),
    ("seed-seller-04", "audiopro@springbox.dev", "AudioPro"),
    ("seed-seller-05", "homecomfort@springbox.dev", "HomeComfort"),
    ("seed-seller-06", "coffeemaster@springbox.dev", "CoffeeMaster"),
    ("seed-seller-07", "kitchenlab@springbox.dev", "KitchenLab"),
    ("seed-seller-08", "sportlife@springbox.dev", "SportLife"),
    ("seed-seller-09", "velodrive@springbox.dev", "VeloDrive"),
    ("seed-seller-10", "homeoffice@springbox.dev", "HomeOffice"),
    ("seed-seller-11", "beautybox@springbox.dev", "BeautyBox"),
    ("seed-seller-12", "greencare@springbox.dev", "GreenCare"),
]

# Category slug -> (prefix, brands, models, price_range, image_pool, attr_template)
CATEGORY_TEMPLATES = {
    "laptops": (
        "Ноутбук",
        ["Apple", "ASUS", "Lenovo", "Dell", "HP", "Acer"],
        ["Pro 14", "ZenBook 15", "ThinkPad X1", "XPS 13", "Spectre x360", "Swift Go"],
        (19999, 119999),
        [
            "https://images.unsplash.com/photo-1517336714731-489689fd1ca8?auto=format&fit=crop&w=900&q=80",
            "https://images.unsplash.com/photo-1611186871348-b1ce696e52c9?auto=format&fit=crop&w=900&q=80",
        ],
        lambda b, i: {"Бренд": b, "ОЗП": f"{random.choice([16, 24, 32])} ГБ", "SSD": f"{random.choice([512, 1024])} ГБ", "Гарантія": "24 міс"},
    ),
    "smartphones": (
        "Смартфон",
        ["Apple", "Samsung", "Xiaomi", "Google", "OnePlus", "Motorola"],
        ["Galaxy S25", "iPhone 16 Pro", "Redmi Note 14", "Pixel 9", "Nord 4", "Edge 50"],
        (6999, 64999),
        [
            "https://images.unsplash.com/photo-1610945415295-d9bbf067e59c?auto=format&fit=crop&w=900&q=80",
            "https://images.unsplash.com/photo-1511707171634-5f897ff02aa9?auto=format&fit=crop&w=900&q=80",
        ],
        lambda b, i: {"Бренд": b, "Пам'ять": f"{random.choice([128, 256, 512])} ГБ", "Екран": "AMOLED 120 Гц", "5G": "Так"},
    ),
    "audio-headphones": (
        "Навушники",
        ["Sony", "Apple", "Bose", "Sennheiser", "JBL", "Marshall"],
        ["WH-1000XM5", "AirPods Max", "QuietComfort", "Momentum 4", "Tune 770NC", "Major V"],
        (1499, 22999),
        [
            "https://images.unsplash.com/photo-1505740420928-5e560c06d30e?auto=format&fit=crop&w=900&q=80",
            "https://images.unsplash.com/photo-1583394838336-acd977736f90?auto=format&fit=crop&w=900&q=80",
        ],
        lambda b, i: {"Бренд": b, "Тип": "Бездротові ANC", "Автономність": f"{random.choice([24, 30, 40, 60])} год", "Bluetooth": "5.3"},
    ),
    "tablets": (
        "Планшет",
        ["Apple", "Samsung", "Xiaomi", "Lenovo"],
        ["iPad Air", "Galaxy Tab S9", "Pad 6 Pro", "Tab P12"],
        (7999, 49999),
        [
            "https://images.unsplash.com/photo-1544244015-0df4b3ffc6b0?auto=format&fit=crop&w=900&q=80",
            "https://images.unsplash.com/photo-1561154464-82e9adf32764?auto=format&fit=crop&w=900&q=80",
        ],
        lambda b, i: {"Бренд": b, "Діагональ": f"{random.choice([10.9, 11.0, 12.4])}\"", "Пам'ять": f"{random.choice([128, 256])} ГБ"},
    ),
    "monitors-peripherals": (
        "Монітор",
        ["LG", "Dell", "Samsung", "ASUS", "BenQ"],
        ["UltraGear 27", "UltraSharp U2723QE", "Odyssey G5", "ProArt PA278", "EX2710Q"],
        (5499, 34999),
        [
            "https://images.unsplash.com/photo-1527443224154-c4a3942d3acf?auto=format&fit=crop&w=900&q=80",
            "https://images.unsplash.com/photo-1586210579191-33b45e38fa2c?auto=format&fit=crop&w=900&q=80",
        ],
        lambda b, i: {"Бренд": b, "Матриця": random.choice(["IPS", "OLED", "VA"]), "Частота": f"{random.choice([75, 144, 165, 240])} Гц"},
    ),
    "tvs": (
        "Телевізор",
        ["Samsung", "LG", "Sony", "Hisense", "TCL"],
        ["QLED 55", "OLED C4", "Bravia XR", "U7K 65", "C845 MiniLED"],
        (12999, 84999),
        ["https://images.unsplash.com/photo-1593359677879-a4bb92f829d1?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "Роздільна здатність": "4K UHD", "Smart TV": "Так"},
    ),
    "smartwatches": (
        "Смарт-годинник",
        ["Apple", "Samsung", "Garmin", "Amazfit", "Huawei"],
        ["Watch Series 10", "Galaxy Watch 7", "Fenix 7", "GTR 4", "Watch GT 5"],
        (3499, 32999),
        ["https://images.unsplash.com/photo-1523275335684-37898b6baf30?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "GPS": "Вбудований", "Водозахист": "5 ATM"},
    ),
    "networking": (
        "Wi-Fi роутер",
        ["ASUS", "TP-Link", "MikroTik", "Ubiquiti", "Keenetic"],
        ["RT-AX58U", "Archer AX73", "hAP ax3", "UniFi Express", "Hopper"],
        (1299, 14999),
        ["https://images.unsplash.com/photo-1544197150-b99a580bb7a8?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "Стандарт": "Wi-Fi 6 / 6E", "Порти": "1 Гбіт/с"},
    ),
    "coffee-machines": (
        "Кавомашина",
        ["DeLonghi", "Philips", "Jura", "Saeco", "Krups"],
        ["Magnifica Evo", "LatteGo 5400", "E8 Piano", "Aulika", "Evidence"],
        (9999, 49999),
        [
            "https://images.unsplash.com/photo-1517668808822-9ebb02f2a0e6?auto=format&fit=crop&w=900&q=80",
            "https://images.unsplash.com/photo-1509042239860-f550ce710b93?auto=format&fit=crop&w=900&q=80",
        ],
        lambda b, i: {"Бренд": b, "Тиск": "15 бар", "Капучинатор": "Автоматичний"},
    ),
    "kitchen-appliances": (
        "Кухонний прилад",
        ["Bosch", "Philips", "Tefal", "Kenwood", "Ninja"],
        ["Airfryer XXL", "MultiGrill", "Titanium Chef", "Blender Pro", "OptiGrill"],
        (1799, 18999),
        ["https://images.unsplash.com/photo-1556910103-1c02745aae4d?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "Потужність": f"{random.choice([800, 1200, 1800, 2200])} Вт"},
    ),
    "home-cleaning": (
        "Пилосос",
        ["Dyson", "Roborock", "Dreame", "Bosch", "Philips"],
        ["V15 Detect", "S8 Pro Ultra", "L20 Ultra", "Unlimited 7", "SpeedPro Max"],
        (4999, 39999),
        ["https://images.unsplash.com/photo-1558317374-067fb5f30001?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "Тип": random.choice(["Робот-пилосос", "Акумуляторний"])},
    ),
    "climate-control": (
        "Кліматичний прилад",
        ["Cooper&Hunter", "Xiaomi", "Dyson", "Electrolux", "Gree"],
        ["Smart Purifier 4", "Air Multiplier", "Nordic Evo", "Humidifier Pro"],
        (2499, 29999),
        ["https://images.unsplash.com/photo-1585771724684-38269d6639fd?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "Площа": f"{random.choice([25, 35, 50])} м²"},
    ),
    "refrigerators": (
        "Холодильник",
        ["Bosch", "Samsung", "LG", "Whirlpool", "Liebherr"],
        ["NoFrost KGN39", "RB38T600", "DoorCooling+", "Total NoFrost"],
        (15999, 54999),
        ["https://images.unsplash.com/photo-1571175443880-49e1d25b2bc5?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "Клас": "A++", "Система": "No Frost"},
    ),
    "washing-machines": (
        "Пральна машина",
        ["LG", "Bosch", "Samsung", "Electrolux", "Whirlpool"],
        ["EcoBubble 8kg", "AI DD Direct", "Serie 6", "PerfectCare 700"],
        (12999, 39999),
        ["https://images.unsplash.com/photo-1626806787461-102c1bfaaea1?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "Завантаження": f"{random.choice([7, 8, 9])} кг", "Віджим": "1400 об/хв"},
    ),
    "bicycles": (
        "Велосипед",
        ["Cannondale", "Trek", "Specialized", "Giant", "Merida"],
        ["Topstone 2", "Marlin 7", "Rockhopper", "Talon 1", "Big.Nine"],
        (16999, 79999),
        [
            "https://images.unsplash.com/photo-1485965120184-e220f721d03e?auto=format&fit=crop&w=900&q=80",
            "https://images.unsplash.com/photo-1532298229144-0ec0c57515c7?auto=format&fit=crop&w=900&q=80",
        ],
        lambda b, i: {"Бренд": b, "Колеса": random.choice(["28\"", "29\""]), "Гальма": "Дискові гідравлічні"},
    ),
    "electric-transport": (
        "Електросамокат",
        ["Ninebot", "Xiaomi", "Kugoo", "Acer", "Navee"],
        ["Max G2", "Scooter 4 Pro", "M4 Pro", "ES Series 5", "N65"],
        (12999, 44999),
        ["https://images.unsplash.com/photo-1558981403-c5f9899a28bc?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "Запас ходу": f"{random.choice([35, 45, 60, 70])} км"},
    ),
    "tourism-camping": (
        "Туристичне спорядження",
        ["Terra Incognita", "Deuter", "Osprey", "MSR", "Naturehike"],
        ["Cloud Up 2", "Futura 32", "Talon 44", "Alfa 3", "PocketRocket"],
        (899, 14999),
        ["https://images.unsplash.com/photo-1504280390367-361c6d9f38f4?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "Призначення": "Туризм / Кемпінг"},
    ),
    "fitness": (
        "Тренажер / Фітнес",
        ["TRX", "Kettler", "FitLogic", "Reebok", "Domyos"],
        ["Pro Suspension", "Kettlebell 16kg", "Yoga Mat Pro", "Dumbbell Set"],
        (599, 24999),
        ["https://images.unsplash.com/photo-1517836357463-d25dfeac3438?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "Категорія": "Фітнес"},
    ),
    "sportswear": (
        "Спортивний одяг",
        ["Nike", "Adidas", "Puma", "Under Armour", "New Balance"],
        ["Dri-FIT Run", "Ultraboost Tee", "Training Hoodie", "HeatGear"],
        (799, 6999),
        ["https://images.unsplash.com/photo-1556906781-9a412961c28c?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "Розмір": random.choice(["S", "M", "L", "XL"])},
    ),
    "furniture-chairs": (
        "Крісло / Меблі",
        ["Herman Miller", "Hator", "DXRacer", "IKEA", "Cougar"],
        ["Aeron", "Arc Fabric", "Markus", "Armor Titan", "Standing Desk"],
        (3499, 44999),
        ["https://images.unsplash.com/photo-1580480055273-228ff5388ef8?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "Навантаження": "до 150 кг"},
    ),
    "lighting": (
        "Світильник",
        ["Philips Hue", "Yeelight", "Xiaomi", "Eglo", "Nanoleaf"],
        ["Lightbar Pro", "LED Desk Lamp", "Shapes Hex", "Smart Bulb E27"],
        (499, 8999),
        ["https://images.unsplash.com/photo-1507473885765-e6ed057f782c?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "Температура": "2700–6500K"},
    ),
    "tools": (
        "Інструмент",
        ["Bosch", "Makita", "DeWalt", "Dnipro-M", "Metabo"],
        ["GSR 18V-50", "DDF485", "DCD777", "CD-182", "BS 18"],
        (1499, 16999),
        ["https://images.unsplash.com/photo-1504148455328-c376907d081c?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "Живлення": "Акумулятор 18V"},
    ),
    "perfumery": (
        "Парфум",
        ["Dior", "Chanel", "YSL", "Tom Ford", "Jo Malone"],
        ["Sauvage EDP", "Bleu de Chanel", "Libre", "Ombre Leather", "Wood Sage"],
        (1899, 9999),
        ["https://images.unsplash.com/photo-1541643600914-78b084683601?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "Об'єм": f"{random.choice([50, 100])} мл"},
    ),
    "skincare": (
        "Догляд за шкірою",
        ["La Roche-Posay", "CeraVe", "The Ordinary", "Vichy", "Bioderma"],
        ["Effaclar Duo+", "SA Cleanser", "Niacinamide 10%", "Mineral 89", "Sensibio H2O"],
        (299, 2499),
        ["https://images.unsplash.com/photo-1556228720-195a672e8a03?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "Об'єм": f"{random.choice([30, 50, 200, 400])} мл"},
    ),
    "vitamins": (
        "Вітаміни / БАД",
        ["Solgar", "NOW Foods", "Optimum Nutrition", "California Gold", "Doctor's Best"],
        ["Omega-3 1000mg", "Vitamin D3 5000", "Magnesium Citrate", "Zinc Picolinate", "Whey Gold"],
        (199, 3499),
        ["https://images.unsplash.com/photo-1584308666744-24d5c474f2ae?auto=format&fit=crop&w=900&q=80"],
        lambda b, i: {"Бренд": b, "Кількість": f"{random.choice([60, 90, 120, 180])} капс."},
    ),
}


def sql_escape(val: str) -> str:
    return val.replace("'", "''")


def main():
    # Fetch active categories from catalog_db
    cat_out = subprocess.check_output(
        [
            "psql",
            "-h", "localhost", "-p", "5432", "-U", "catalog_user", "-d", "catalog_db",
            "-t", "-A", "-F", "|",
            "-c", "SELECT id, slug, name FROM categories WHERE status = 'ACTIVE' ORDER BY sort_order, name;",
        ],
        env={**os.environ, "PGPASSWORD": "catalog_secret"},
        text=True,
    )
    categories = [line.split("|") for line in cat_out.strip().splitlines() if "|" in line]
    if not categories:
        raise RuntimeError("No active categories found in catalog_db")

    # 1. Insert 12 sellers into auth_db
    auth_sql = []
    for idx, (sub, email, name) in enumerate(SELLERS, start=1):
        uid = str(uuid.uuid5(uuid.NAMESPACE_DNS, f"springbox-seller-{idx}"))
        auth_sql.append(
            f"INSERT INTO users (id, cognito_sub, email, full_name, role, status) "
            f"VALUES ('{uid}', '{sub}', '{email}', '{sql_escape(name)}', 'SELLER', 'ACTIVE') "
            f"ON CONFLICT (email) DO NOTHING;"
        )

    subprocess.run(
        ["psql", "-h", "localhost", "-p", "5432", "-U", "auth_user", "-d", "auth_db", "-v", "ON_ERROR_STOP=1"],
        input="\n".join(auth_sql),
        env={**os.environ, "PGPASSWORD": "auth_secret"},
        text=True,
        check=True,
        stdout=subprocess.DEVNULL,
    )

    # 2. Generate 1000+ products across categories (42 per category -> 1050 products for 25 categories)
    per_category = max(42, (1000 // len(categories)) + 2)
    catalog_sql = ["BEGIN;"]
    count = 0
    for cat_id, cat_slug, cat_name in categories:
        tpl = CATEGORY_TEMPLATES.get(
            cat_slug,
            (
                cat_name,
                ["SpringBox", "ProLine", "Prime", "Nordic"],
                ["Classic", "Pro", "Ultra", "Max"],
                (499, 9999),
                ["https://images.unsplash.com/photo-1523275335684-37898b6baf30?auto=format&fit=crop&w=900&q=80"],
                lambda b, i: {"Бренд": b, "Гарантія": "12 міс"},
            ),
        )
        prefix, brands, models, (p_min, p_max), imgs, attr_fn = tpl
        for idx in range(1, per_category + 1):
            brand = brands[(idx + count) % len(brands)]
            model = models[(idx * 3 + count) % len(models)]
            edition = random.choice(["2025", "SE", "Plus", "Lite", "Pro", "Edition"])
            title = f"{prefix} {brand} {model} {edition} #{idx:02d}"
            slug = f"seed-{cat_slug}-{idx:03d}"
            desc = (
                f"{title} у категорії {cat_name}. Офіційна гарантія, швидка доставка по Україні, "
                f"перевірена якість від продавця."
            )
            price = round(random.randint(p_min, p_max) / 10) * 10 - 1
            if price < 99:
                price = 199
            stock = 0 if (idx % 7 == 0) else random.randint(1, 50)
            seller_sub = SELLERS[(count + idx) % len(SELLERS)][0]
            attrs = json.dumps(attr_fn(brand, idx), ensure_ascii=False)
            prod_id = str(uuid.uuid5(uuid.NAMESPACE_DNS, f"springbox-prod-{slug}"))

            catalog_sql.append(
                f"INSERT INTO products (id, seller_sub, category_id, title, slug, description, price, currency, stock_quantity, attributes_json, status) "
                f"VALUES ('{prod_id}', '{seller_sub}', '{cat_id}', '{sql_escape(title)}', '{slug}', '{sql_escape(desc)}', "
                f"{price:.2f}, 'UAH', {stock}, '{sql_escape(attrs)}', 'ACTIVE') "
                f"ON CONFLICT (slug) DO NOTHING;"
            )

            img_url = imgs[(idx + count) % len(imgs)]
            media_id = str(uuid.uuid5(uuid.NAMESPACE_DNS, f"springbox-media-{slug}-0"))
            catalog_sql.append(
                f"INSERT INTO product_media (id, product_id, s3_key, url, media_type, is_main, sort_order) "
                f"VALUES ('{media_id}', '{prod_id}', 'seed/{slug}.jpg', '{img_url}', 'IMAGE', TRUE, 0) "
                f"ON CONFLICT (id) DO NOTHING;"
            )
            count += 1

    catalog_sql.append("COMMIT;")

    subprocess.run(
        ["psql", "-h", "localhost", "-p", "5432", "-U", "catalog_user", "-d", "catalog_db", "-v", "ON_ERROR_STOP=1"],
        input="\n".join(catalog_sql),
        env={**os.environ, "PGPASSWORD": "catalog_secret"},
        text=True,
        check=True,
        stdout=subprocess.DEVNULL,
    )

    print(f"Seeded {len(SELLERS)} sellers and {count} products across {len(categories)} categories.")


if __name__ == "__main__":
    main()
