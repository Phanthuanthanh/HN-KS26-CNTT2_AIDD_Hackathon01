import { useCallback, useEffect, useState } from "react";

const INITIAL_FORM = {
  petName: "",
  ownerName: "",
  kennelType: "SMALL",
  checkInDate: "2026-12-24",
  nights: 2,
};

function formatVnd(amount) {
  return `${Number(amount || 0).toLocaleString("vi-VN")} đ`;
}

async function requestJson(url, options = {}) {
  const res = await fetch(url, options);
  const text = await res.text();
  let data = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = null;
    }
  }
  if (!res.ok) {
    throw new Error((data && data.error) || `Lỗi HTTP ${res.status}`);
  }
  return data;
}

export default function App() {
  const [today, setToday] = useState("...");
  const [stays, setStays] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [statusFilter, setStatusFilter] = useState("");
  const [petNameFilter, setPetNameFilter] = useState("");
  const [reportDate, setReportDate] = useState("2026-12-26");
  const [report, setReport] = useState(null);
  const [banner, setBanner] = useState(null);

  const [rescheduleTarget, setRescheduleTarget] = useState(null);
  const [rescheduleDate, setRescheduleDate] = useState("");
  const [completeTarget, setCompleteTarget] = useState(null);
  const [loyaltyCode, setLoyaltyCode] = useState("");
  const [historyPanel, setHistoryPanel] = useState(null);
  const [busy, setBusy] = useState(false);

  const loadStays = useCallback(async (petNameVal = petNameFilter, statusVal = statusFilter) => {
    const params = new URLSearchParams();
    if (petNameVal && petNameVal.trim() !== "") {
      params.set("petName", petNameVal);
    }
    if (statusVal && statusVal !== "") {
      params.set("status", statusVal);
    }
    const qs = params.toString();
    const data = await requestJson(`/api/stays${qs ? `?${qs}` : ""}`);
    setStays(Array.isArray(data) ? data : []);
  }, [petNameFilter, statusFilter]);

  const loadReport = useCallback(async (dateVal = reportDate) => {
    const params = new URLSearchParams();
    if (dateVal) {
      params.set("date", dateVal);
    }
    const data = await requestJson(`/api/reports/daily?${params.toString()}`);
    setReport(data);
  }, [reportDate]);

  useEffect(() => {
    requestJson("/api/health")
      .then((data) => {
        setToday(data.today || "2026-12-20");
        return Promise.all([loadStays("", ""), loadReport("2026-12-26")]);
      })
      .catch((err) => {
        setBanner({
          type: "err",
          text: err.message || "Chưa kết nối được Backend tại cổng 8080.",
        });
      });
    // Initial mount load only
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  async function handleCreateStay(e) {
    e.preventDefault();
    setBusy(true);
    try {
      const created = await requestJson("/api/stays", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          petName: form.petName,
          ownerName: form.ownerName,
          kennelType: form.kennelType,
          checkInDate: form.checkInDate,
          nights: Number(form.nights),
        }),
      });
      setBanner({
        type: "ok",
        text: `Đã tạo đơn #${created.id} cho ${created.petName} (${formatVnd(created.totalPrice)}).`,
      });
      setForm({ ...INITIAL_FORM, checkInDate: form.checkInDate });
      await Promise.all([loadStays(), loadReport()]);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setBusy(false);
    }
  }

  async function handleFilter() {
    setBusy(true);
    try {
      await loadStays(petNameFilter, statusFilter);
      setBanner(null);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setBusy(false);
    }
  }

  async function handleResetFilter() {
    setPetNameFilter("");
    setStatusFilter("");
    setBusy(true);
    try {
      await loadStays("", "");
      setBanner(null);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setBusy(false);
    }
  }

  async function handleCancelStay(stay) {
    setBusy(true);
    try {
      const updated = await requestJson(`/api/stays/${stay.id}/cancel`, {
        method: "POST",
      });
      setBanner({
        type: "ok",
        text: `Đã huỷ đơn #${updated.id} (${updated.petName}).`,
      });
      if (rescheduleTarget?.id === stay.id) setRescheduleTarget(null);
      if (completeTarget?.id === stay.id) setCompleteTarget(null);
      await Promise.all([loadStays(), loadReport()]);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setBusy(false);
    }
  }

  async function handleRescheduleSubmit(e) {
    e.preventDefault();
    if (!rescheduleTarget) return;
    setBusy(true);
    try {
      const result = await requestJson(`/api/stays/${rescheduleTarget.id}/reschedule`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ newDate: rescheduleDate }),
      });
      setBanner({
        type: "ok",
        text: `Đã đổi lịch đơn #${result.stay.id} sang ${result.stay.checkInDate}. Phí đổi lần này: ${formatVnd(result.fee)}.`,
      });
      setHistoryPanel({
        stayId: result.stay.id,
        petName: result.stay.petName,
        rescheduleCount: result.stay.rescheduleCount,
        totalFee: result.stay.totalFee,
        history: result.history || [],
      });
      setRescheduleTarget(null);
      setRescheduleDate("");
      await Promise.all([loadStays(), loadReport()]);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setBusy(false);
    }
  }

  async function handleCompleteSubmit(e) {
    e.preventDefault();
    if (!completeTarget) return;
    setBusy(true);
    try {
      const updated = await requestJson(`/api/stays/${completeTarget.id}/complete`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ loyaltyCode: loyaltyCode.trim() }),
      });
      setBanner({
        type: "ok",
        text: `Đã hoàn tất đơn #${updated.id}. Giảm giá: ${formatVnd(updated.discount)}, Thực thu: ${formatVnd(updated.finalAmount)}.`,
      });
      setCompleteTarget(null);
      setLoyaltyCode("");
      await Promise.all([loadStays(), loadReport()]);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setBusy(false);
    }
  }

  async function handleViewHistory(stay) {
    setBusy(true);
    try {
      const data = await requestJson(`/api/stays/${stay.id}/reschedule-history`);
      setHistoryPanel({
        stayId: data.stayId,
        petName: stay.petName,
        rescheduleCount: data.rescheduleCount,
        totalFee: data.totalFee,
        history: data.history || [],
      });
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setBusy(false);
    }
  }

  async function handleFetchReport() {
    setBusy(true);
    try {
      await loadReport(reportDate);
      setBanner(null);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setBusy(false);
    }
  }

  return (
    <div>
      <h1>PawCare - Quản lý lịch lưu trú thú cưng</h1>
      <div className="meta">Ngày hệ thống (TODAY): {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn lưu trú mới</h3>
        <form className="form-grid" onSubmit={handleCreateStay}>
          <input
            placeholder="Tên thú cưng"
            value={form.petName}
            onChange={(e) => setForm({ ...form, petName: e.target.value })}
            required
          />
          <input
            placeholder="Tên chủ nuôi"
            value={form.ownerName}
            onChange={(e) => setForm({ ...form, ownerName: e.target.value })}
            required
          />
          <select
            value={form.kennelType}
            onChange={(e) => setForm({ ...form, kennelType: e.target.value })}
          >
            <option value="SMALL">Chuồng SMALL (200.000/đêm)</option>
            <option value="LARGE">Chuồng LARGE (250.000/đêm)</option>
          </select>
          <input
            type="date"
            value={form.checkInDate}
            onChange={(e) => setForm({ ...form, checkInDate: e.target.value })}
            required
          />
          <input
            type="number"
            min="1"
            max="30"
            value={form.nights}
            onChange={(e) => setForm({ ...form, nights: e.target.value })}
            required
          />
          <button type="submit" disabled={busy}>
            Đặt lịch
          </button>
        </form>
      </div>

      <div className="card">
        <h3>Danh sách đơn lưu trú</h3>
        <div className="filter-row">
          <input
            placeholder="Tìm theo tên thú cưng..."
            value={petNameFilter}
            onChange={(e) => setPetNameFilter(e.target.value)}
          />
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            <option value="BOOKED">BOOKED</option>
            <option value="CANCELLED">CANCELLED</option>
            <option value="COMPLETED">COMPLETED</option>
          </select>
          <button type="button" onClick={handleFilter} disabled={busy}>
            Lọc
          </button>
          <button type="button" className="secondary" onClick={handleResetFilter} disabled={busy}>
            Đặt lại
          </button>
        </div>

        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>ID</th>
                <th>Thú cưng</th>
                <th>Chủ nuôi</th>
                <th>Chuồng</th>
                <th>Ngày nhận</th>
                <th>Số đêm</th>
                <th>Tổng tiền</th>
                <th>Phí đổi</th>
                <th>Số lần đổi</th>
                <th>Giảm giá</th>
                <th>Thực thu</th>
                <th>Trạng thái</th>
                <th>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {stays.length === 0 ? (
                <tr>
                  <td colSpan="13">Không có đơn lưu trú phù hợp.</td>
                </tr>
              ) : (
                stays.map((stay) => (
                  <tr key={stay.id}>
                    <td>{stay.id}</td>
                    <td>{stay.petName}</td>
                    <td>{stay.ownerName}</td>
                    <td>{stay.kennelType}</td>
                    <td>{stay.checkInDate}</td>
                    <td>{stay.nights}</td>
                    <td>{formatVnd(stay.totalPrice)}</td>
                    <td>{formatVnd(stay.totalFee)}</td>
                    <td>{stay.rescheduleCount || 0}</td>
                    <td>{formatVnd(stay.discount)}</td>
                    <td>{stay.status === "COMPLETED" ? formatVnd(stay.finalAmount) : "-"}</td>
                    <td>
                      <span className={`badge badge-${stay.status.toLowerCase()}`}>{stay.status}</span>
                    </td>
                    <td>
                      <div className="actions-cell">
                        {stay.status === "BOOKED" && (
                          <>
                            <button
                              type="button"
                              className="secondary small-btn"
                              disabled={busy}
                              onClick={() => {
                                setCompleteTarget(null);
                                setRescheduleTarget(stay);
                                setRescheduleDate(stay.checkInDate);
                              }}
                            >
                              Đổi ngày
                            </button>
                            <button
                              type="button"
                              className="small-btn ok-btn"
                              disabled={busy}
                              onClick={() => {
                                setRescheduleTarget(null);
                                setCompleteTarget(stay);
                                setLoyaltyCode("");
                              }}
                            >
                              Hoàn tất
                            </button>
                            <button
                              type="button"
                              className="small-btn"
                              disabled={busy}
                              onClick={() => handleCancelStay(stay)}
                            >
                              Huỷ
                            </button>
                          </>
                        )}
                        <button
                          type="button"
                          className="secondary small-btn"
                          disabled={busy}
                          onClick={() => handleViewHistory(stay)}
                        >
                          Lịch sử
                        </button>
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        {rescheduleTarget && (
          <form className="inline-panel" onSubmit={handleRescheduleSubmit}>
            <strong>
              Đổi ngày nhận chuồng cho đơn #{rescheduleTarget.id} ({rescheduleTarget.petName} — hiện tại:{" "}
              {rescheduleTarget.checkInDate}, đã đổi {rescheduleTarget.rescheduleCount}/2 lần):
            </strong>
            <div className="filter-row inline-inputs">
              <input
                type="date"
                value={rescheduleDate}
                onChange={(e) => setRescheduleDate(e.target.value)}
                required
              />
              <button type="submit" disabled={busy}>
                Xác nhận đổi lịch
              </button>
              <button
                type="button"
                className="secondary"
                onClick={() => setRescheduleTarget(null)}
              >
                Đóng
              </button>
            </div>
          </form>
        )}

        {completeTarget && (
          <form className="inline-panel" onSubmit={handleCompleteSubmit}>
            <strong>
              Hoàn tất & thanh toán đơn #{completeTarget.id} ({completeTarget.petName}, {completeTarget.nights} đêm — Tổng gốc{" "}
              {formatVnd(completeTarget.totalPrice)} + Phí đổi {formatVnd(completeTarget.totalFee)}):
            </strong>
            <div className="filter-row inline-inputs">
              <input
                placeholder="Mã ưu đãi (tuỳ chọn, VD: PAW10)"
                value={loyaltyCode}
                onChange={(e) => setLoyaltyCode(e.target.value)}
              />
              <button type="submit" className="ok-btn" disabled={busy}>
                Xác nhận hoàn tất
              </button>
              <button
                type="button"
                className="secondary"
                onClick={() => setCompleteTarget(null)}
              >
                Đóng
              </button>
            </div>
          </form>
        )}

        {historyPanel && (
          <div className="inline-panel">
            <div className="panel-header">
              <strong>
                Lịch sử đổi lịch đơn #{historyPanel.stayId} ({historyPanel.petName}) — Số lần đổi:{" "}
                {historyPanel.rescheduleCount}/2 | Tổng phí đổi: {formatVnd(historyPanel.totalFee)}
              </strong>
              <button type="button" className="secondary small-btn" onClick={() => setHistoryPanel(null)}>
                Đóng
              </button>
            </div>
            {historyPanel.history.length === 0 ? (
              <div className="muted">Đơn này chưa có lần đổi lịch nào.</div>
            ) : (
              <table>
                <thead>
                  <tr>
                    <th>Lần</th>
                    <th>Ngày cũ</th>
                    <th>Ngày mới</th>
                    <th>Báo trước (ngày)</th>
                    <th>Phí đổi</th>
                    <th>Ngày thực hiện</th>
                  </tr>
                </thead>
                <tbody>
                  {historyPanel.history.map((item, idx) => (
                    <tr key={item.id}>
                      <td>{idx + 1}</td>
                      <td>{item.oldDate}</td>
                      <td>{item.newDate}</td>
                      <td>{item.daysBefore}</td>
                      <td>{formatVnd(item.fee)}</td>
                      <td>{item.rescheduledAt}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        )}
      </div>

      <div className="card">
        <h3>Báo cáo công suất và doanh thu theo ngày</h3>
        <div className="filter-row">
          <input type="date" value={reportDate} onChange={(e) => setReportDate(e.target.value)} />
          <button type="button" onClick={handleFetchReport} disabled={busy}>
            Xem báo cáo
          </button>
        </div>

        {report && (
          <div className="report-grid">
            <div className="report-box">
              <h4>Công suất BOOKED ngày {report.date}</h4>
              <p>
                Chuồng <strong>SMALL</strong>: Đã dùng{" "}
                <strong>{report.capacity.small.used}</strong> / {report.capacity.small.max} — Còn trống{" "}
                <strong>{report.capacity.small.available}</strong>
              </p>
              <p>
                Chuồng <strong>LARGE</strong>: Đã dùng{" "}
                <strong>{report.capacity.large.used}</strong> / {report.capacity.large.max} — Còn trống{" "}
                <strong>{report.capacity.large.available}</strong>
              </p>
            </div>
            <div className="report-box">
              <h4>Doanh thu COMPLETED ngày {report.date}</h4>
              <p>
                Số đơn hoàn tất: <strong>{report.revenue.completedCount}</strong>
              </p>
              <p>
                Doanh thu gốc (totalPrice): <strong>{formatVnd(report.revenue.grossRevenue)}</strong>
              </p>
              <p>
                Tổng phí đổi lịch (totalFee):{" "}
                <strong>{formatVnd(report.revenue.totalRescheduleFee)}</strong>
              </p>
              <p>
                Tổng giảm giá (discount): <strong>{formatVnd(report.revenue.totalDiscount)}</strong>
              </p>
              <p>
                Doanh thu thực thu (finalAmount):{" "}
                <strong>{formatVnd(report.revenue.netRevenue)}</strong>
              </p>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
