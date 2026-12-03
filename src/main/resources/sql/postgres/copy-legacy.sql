-- The legacy tables in public remain available for comparison and recovery.
LOCK TABLE public.nguoidung, public.dondatcho, public.ve, public.giaodich IN SHARE MODE;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM public.ve WHERE trang_thai IN ('HELD', 'ISSUED') AND don_dat_cho_id IS NULL) THEN
        RAISE EXCEPTION 'An occupied legacy seat has no order. Reconcile it before migrating.';
    END IF;
    IF EXISTS (
        SELECT 1 FROM public.ve
        GROUP BY loai_phuong_tien, so_hieu_chuyen, gio_di, diem_di, diem_den
        HAVING min(gio_den) <> max(gio_den) OR min(ten_phuong_tien) <> max(ten_phuong_tien)
    ) THEN
        RAISE EXCEPTION 'Conflicting departure details in legacy inventory.';
    END IF;
    IF to_regclass('public.quytacgiave') IS NOT NULL THEN
        LOCK TABLE public.quytacgiave IN SHARE MODE;
        INSERT INTO QuyTacGiaVe
        SELECT loai_phuong_tien, phi_dich_vu, ty_le_huy_som, ty_le_huy_gan_gio, ty_le_huy_sat_gio,
               ty_le_doi, gio_mo_ban_som, so_cho_mo_ban_som
        FROM public.quytacgiave
        ON CONFLICT (loai_phuong_tien) DO UPDATE SET
            phi_dich_vu = excluded.phi_dich_vu, ty_le_huy_som = excluded.ty_le_huy_som,
            ty_le_huy_gan_gio = excluded.ty_le_huy_gan_gio, ty_le_huy_sat_gio = excluded.ty_le_huy_sat_gio,
            ty_le_doi = excluded.ty_le_doi, gio_mo_ban_som = excluded.gio_mo_ban_som,
            so_cho_mo_ban_som = excluded.so_cho_mo_ban_som;
    END IF;
END $$;

INSERT INTO NguoiDung (id, ten_dang_nhap, mat_khau, ho_ten, email, so_dien_thoai, vai_tro, trang_thai, ngay_tao)
SELECT id, ten_dang_nhap, mat_khau, ho_ten, email, so_dien_thoai, vai_tro, trang_thai, ngay_tao
FROM public.nguoidung;

INSERT INTO DonDatCho (id, ma_dat_cho, nguoi_dung_id, ten_khach_hang, so_dien_thoai, email,
    loai_phuong_tien, diem_di, diem_den, ngay_di, ngay_ve, la_khu_hoi, so_luong_khach,
    tong_tien, trang_thai, han_giu_cho, ly_do_huy, ngay_tao, ngay_cap_nhat)
SELECT id, ma_dat_cho, nguoi_dung_id, ten_khach_hang, so_dien_thoai, email,
    loai_phuong_tien, diem_di, diem_den, ngay_di, ngay_ve, la_khu_hoi, so_luong_khach,
    tong_tien, trang_thai, han_giu_cho, ly_do_huy, ngay_tao, ngay_cap_nhat
FROM public.dondatcho;

INSERT INTO GiaoDich (id, don_dat_cho_id, ma_giao_dich, so_tien, phuong_thuc, trang_thai,
    ma_tham_chieu, ghi_chu, thoi_gian_giao_dich)
SELECT id, don_dat_cho_id, ma_giao_dich, so_tien, phuong_thuc, trang_thai,
    ma_tham_chieu, ghi_chu, thoi_gian_giao_dich
FROM public.giaodich;

-- Optional columns cover earlier versions of the Render database as well.
CREATE TEMP TABLE source_tickets ON COMMIT DROP AS
SELECT v.*,
    (to_jsonb(v)->>'gio_di_du_kien')::timestamp AS revised_departure,
    to_jsonb(v)->>'thong_bao_lich' AS schedule_notice,
    (to_jsonb(v)->>'ngay_sinh')::date AS birth_date,
    to_jsonb(v)->>'danh_xung' AS title,
    to_jsonb(v)->>'so_ghe_chon' AS selected_seat,
    COALESCE((to_jsonb(v)->>'hanh_ly_kg')::int, 0) AS baggage_kg
FROM public.ve v;

INSERT INTO ChuyenDi (id, loai_phuong_tien, so_hieu_chuyen, ten_phuong_tien, diem_di, diem_den,
    gio_di, gio_den, gio_di_du_kien, thong_bao_lich)
SELECT min(id), loai_phuong_tien, so_hieu_chuyen, max(ten_phuong_tien), diem_di, diem_den,
    gio_di, max(gio_den), max(revised_departure), max(schedule_notice)
FROM source_tickets
GROUP BY loai_phuong_tien, so_hieu_chuyen, gio_di, diem_di, diem_den;

CREATE TEMP TABLE seat_links ON COMMIT DROP AS
SELECT v.id AS old_id, c.id AS trip_id,
    first_value(v.id) OVER (
        PARTITION BY c.id, upper(trim(v.so_ghe))
        ORDER BY (v.trang_thai IN ('HELD', 'ISSUED')) DESC, v.id
    ) AS seat_id
FROM source_tickets v
JOIN ChuyenDi c USING (loai_phuong_tien, so_hieu_chuyen, gio_di, diem_di, diem_den);

INSERT INTO ChoChuyen (id, chuyen_di_id, so_ghe, hang_ve, gia_goc, phu_phi, ngay_tao)
SELECT v.id, m.trip_id, upper(trim(v.so_ghe)), v.hang_ve, v.gia_goc, v.phu_phi, v.ngay_tao
FROM source_tickets v JOIN seat_links m ON m.old_id = v.id AND m.seat_id = v.id;

CREATE TEMP TABLE sold_tickets ON COMMIT DROP AS
WITH by_leg AS (
    SELECT v.*, r.la_khu_hoi AND (
        (v.diem_di = r.diem_den AND v.diem_den = r.diem_di)
        OR (v.loai_phuong_tien = 'AIR'
            AND substring(v.diem_di FROM '\(([A-Z]{3})\)') = substring(r.diem_den FROM '\(([A-Z]{3})\)')
            AND substring(v.diem_den FROM '\(([A-Z]{3})\)') = substring(r.diem_di FROM '\(([A-Z]{3})\)'))
    ) IS TRUE AS is_return_leg
    FROM source_tickets v JOIN DonDatCho r ON r.id = v.don_dat_cho_id
), by_person AS (
    SELECT *, row_number() OVER (
        PARTITION BY don_dat_cho_id, ten_hanh_khach, so_cccd, birth_date, title, loai_khach, is_return_leg
        ORDER BY id
    ) AS same_person_ordinal
    FROM by_leg
)
SELECT *, dense_rank() OVER (
    PARTITION BY don_dat_cho_id
    ORDER BY ten_hanh_khach, so_cccd, birth_date, title, loai_khach, same_person_ordinal
) AS person_number
FROM by_person;

INSERT INTO HanhKhachDatCho (don_dat_cho_id, so_thu_tu, ho_ten, so_giay_to, ngay_sinh, danh_xung, loai_khach)
SELECT DISTINCT don_dat_cho_id, person_number, ten_hanh_khach, so_cccd, birth_date, title, loai_khach
FROM sold_tickets;

INSERT INTO Ve (id, cho_chuyen_id, hanh_khach_id, chieu_ve, trang_thai, ma_ve_dien_tu,
    du_lieu_qr, so_ghe_chon, hanh_ly_kg, gia_goc_ap_dung, phi_dich_vu, phu_phi, phi_hanh_ly, gia_cuoi, ngay_tao)
SELECT v.id, m.seat_id, p.id, v.is_return_leg,
    CASE WHEN v.trang_thai IN ('HELD', 'ISSUED', 'REPLACED') THEN v.trang_thai ELSE 'CANCELLED' END,
    v.ma_ve_dien_tu, v.du_lieu_qr, v.selected_seat, v.baggage_kg,
    v.gia_cuoi - v.phi_dich_vu - fees.seat_fee - fees.baggage_fee,
    v.phi_dich_vu, fees.seat_fee, fees.baggage_fee, v.gia_cuoi, v.ngay_tao
FROM sold_tickets v JOIN seat_links m ON m.old_id = v.id
JOIN HanhKhachDatCho p ON p.don_dat_cho_id = v.don_dat_cho_id AND p.so_thu_tu = v.person_number
CROSS JOIN LATERAL (
    SELECT CASE WHEN v.birth_date IS NOT NULL AND v.selected_seat IS NULL THEN 0 ELSE v.phu_phi END AS seat_fee,
           CASE v.baggage_kg WHEN 20 THEN 200000 WHEN 30 THEN 350000 ELSE 0 END AS baggage_fee
) fees;

DO $$
DECLARE
    standalone_count bigint := 0;
    current_table text;
BEGIN
    IF to_regclass('public.pheduyetdondatcho') IS NOT NULL THEN
        LOCK TABLE public.pheduyetdondatcho IN SHARE MODE;
        UPDATE DonDatCho booking
        SET nguoi_duyet_id = approval.nguoi_duyet_id, ngay_duyet = approval.ngay_duyet
        FROM public.pheduyetdondatcho approval WHERE booking.id = approval.don_dat_cho_id;
    END IF;

    IF to_regclass('public.lichlamviectuvan') IS NOT NULL THEN
        LOCK TABLE public.lichlamviectuvan IN SHARE MODE;
        INSERT INTO LichLamViecTuVan (id, nhan_vien_id, ngay_lam_viec, gio_bat_dau, gio_ket_thuc)
        SELECT id, nhan_vien_id, ngay_lam_viec, gio_bat_dau, gio_ket_thuc FROM public.lichlamviectuvan;
    END IF;
    PERFORM setval(pg_get_serial_sequence('tobigo.lichlamviectuvan', 'id'),
        coalesce(max(id), 1), count(*) > 0) FROM LichLamViecTuVan;

    IF to_regclass('public.lichhentuvan') IS NOT NULL THEN
        LOCK TABLE public.lichhentuvan IN SHARE MODE;
        INSERT INTO LichLamViecTuVan (nhan_vien_id, ngay_lam_viec, gio_bat_dau, gio_ket_thuc)
        SELECT DISTINCT nhan_vien_id, ngay_hen::date, time '08:00', time '17:30'
        FROM public.lichhentuvan WHERE nhan_vien_id IS NOT NULL
        ON CONFLICT (nhan_vien_id, ngay_lam_viec) DO NOTHING;
        INSERT INTO LichHenTuVan (id, ma_lich_hen, lich_lam_viec_id, ho_ten, so_dien_thoai, email,
            ngay_hen, loai_phuong_tien, ghi_chu, trang_thai, ngay_tao)
        SELECT a.id, a.ma_lich_hen, d.id, a.ho_ten, a.so_dien_thoai, a.email,
            a.ngay_hen, a.loai_phuong_tien, a.ghi_chu, a.trang_thai, a.ngay_tao
        FROM public.lichhentuvan a LEFT JOIN LichLamViecTuVan d
            ON d.nhan_vien_id = a.nhan_vien_id AND d.ngay_lam_viec = a.ngay_hen::date;
        SELECT count(*) INTO standalone_count FROM public.lichhentuvan;
    END IF;
    PERFORM setval(pg_get_serial_sequence('tobigo.lichhentuvan', 'id'),
        coalesce(max(id), 1), count(*) > 0) FROM LichHenTuVan;

    INSERT INTO LichLamViecTuVan (nhan_vien_id, ngay_lam_viec, gio_bat_dau, gio_ket_thuc)
    SELECT DISTINCT nhan_vien_tu_van_id, ngay_hen_tu_van::date, time '08:00', time '17:30'
    FROM public.dondatcho WHERE co_hen_tu_van AND nhan_vien_tu_van_id IS NOT NULL AND ngay_hen_tu_van IS NOT NULL
    ON CONFLICT (nhan_vien_id, ngay_lam_viec) DO NOTHING;

    INSERT INTO LichHenTuVan (ma_lich_hen, don_dat_cho_id, lich_lam_viec_id, ho_ten, so_dien_thoai, email,
        ngay_hen, loai_phuong_tien, ghi_chu, trang_thai, ngay_tao)
    SELECT 'APPT-LEGACY-' || r.id, r.id, d.id, r.ten_khach_hang, r.so_dien_thoai, r.email,
        r.ngay_hen_tu_van, r.loai_phuong_tien, r.ghi_chu_tu_van, r.trang_thai_tu_van, r.ngay_tao
    FROM public.dondatcho r LEFT JOIN LichLamViecTuVan d
        ON d.nhan_vien_id = r.nhan_vien_tu_van_id AND d.ngay_lam_viec = r.ngay_hen_tu_van::date
    WHERE r.co_hen_tu_van;

    IF (SELECT count(*) FROM LichHenTuVan) <> standalone_count
            + (SELECT count(*) FROM public.dondatcho WHERE co_hen_tu_van) THEN
        RAISE EXCEPTION 'Appointment preservation check failed.';
    END IF;

    IF (SELECT count(*) FROM NguoiDung) <> (SELECT count(*) FROM public.nguoidung)
        OR (SELECT count(*) FROM DonDatCho) <> (SELECT count(*) FROM public.dondatcho)
        OR (SELECT count(*) FROM GiaoDich) <> (SELECT count(*) FROM public.giaodich)
        OR (SELECT count(*) FROM Ve) <> (SELECT count(*) FROM public.ve WHERE don_dat_cho_id IS NOT NULL)
        OR EXISTS (
            SELECT 1 FROM public.ve old JOIN Ve current ON current.id = old.id
            WHERE (old.gia_cuoi, old.ma_ve_dien_tu, old.du_lieu_qr)
                IS DISTINCT FROM (current.gia_cuoi, current.ma_ve_dien_tu, current.du_lieu_qr)
        ) THEN
        RAISE EXCEPTION 'Legacy data preservation check failed.';
    END IF;

    FOREACH current_table IN ARRAY ARRAY['nguoidung', 'dondatcho', 'giaodich', 'chuyendi', 'chochuyen', 've']
    LOOP
        EXECUTE format(
            'SELECT setval(pg_get_serial_sequence(%L, ''id''), coalesce(max(id), 1), count(*) > 0) FROM %I',
            'tobigo.' || current_table, current_table
        );
    END LOOP;
END $$;
