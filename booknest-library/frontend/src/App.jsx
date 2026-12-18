import { useEffect, useState } from "react";
import {
  createLoan,
  fetchBooks,
  fetchHealth,
  fetchLoanDetail,
  fetchLoans,
  fetchMembers,
  pickUpLoan,
  renewLoan,
} from "./api/loansApi";

const STATUS_LABELS = {
  RESERVED: "Đã đặt",
  BORROWED: "Đang mượn",
  RETURNED: "Đã trả",
  CANCELLED: "Đã huỷ",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

export default function App() {
  const [today, setToday] = useState("...");
  const [books, setBooks] = useState([]);
  const [members, setMembers] = useState([]);
  const [loans, setLoans] = useState([]);
  const [form, setForm] = useState({ memberId: "", bookId: "", borrowDate: "" });
  const [filters, setFilters] = useState({ status: "", keyword: "", memberId: "" });
  const [banner, setBanner] = useState(null);
  const [renewTarget, setRenewTarget] = useState(null);
  const [extraDaysInput, setExtraDaysInput] = useState("3");
  const [historyPanel, setHistoryPanel] = useState(null);

  async function refreshList(nextFilters = filters) {
    try {
      const [healthData, loansData, membersData] = await Promise.all([
        fetchHealth(),
        fetchLoans(nextFilters),
        fetchMembers(),
      ]);
      setToday(healthData.today);
      setLoans(loansData.loans);
      setMembers(membersData.members);
      setForm((prev) => ({
        memberId: prev.memberId || (membersData.members[0] ? String(membersData.members[0].id) : ""),
        bookId: prev.bookId,
        borrowDate: prev.borrowDate || healthData.today,
      }));
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
    fetchBooks()
      .then((data) => {
        setBooks(data.books);
        setForm((prev) => ({
          ...prev,
          bookId: prev.bookId || (data.books[0] ? String(data.books[0].id) : ""),
        }));
      })
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createLoan({
        ...form,
        memberId: Number(form.memberId),
        bookId: Number(form.bookId),
      });
      setBanner({ type: "ok", text: `Đã tạo phiếu mượn #${data.loan.id}, hạn trả ${data.loan.dueDate}` });
      setForm((prev) => ({ ...prev, borrowDate: today !== "..." ? today : prev.borrowDate }));
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handlePickUp(loanId) {
    try {
      const data = await pickUpLoan(loanId);
      setBanner({
        type: "ok",
        text: `Đã nhận sách cho phiếu #${data.loan.id} (hạn trả giữ nguyên ${data.loan.dueDate})`,
      });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openRenew(loan) {
    setRenewTarget(loan);
    setExtraDaysInput("3");
  }

  async function handleRenewSubmit(event) {
    event.preventDefault();
    if (!renewTarget) return;
    try {
      const parsedDays = Number(extraDaysInput);
      const data = await renewLoan(renewTarget.id, parsedDays);
      setBanner({
        type: "ok",
        text: `Đã gia hạn phiếu #${data.loan.id} thêm ${parsedDays} ngày → hạn mới ${data.loan.dueDate}, phạt lần này: ${money(data.fine)}`,
      });
      setRenewTarget(null);
      setHistoryPanel({ loan: data.loan, history: data.history });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleViewHistory(loanId) {
    try {
      const data = await fetchLoanDetail(loanId);
      setHistoryPanel({ loan: data.loan, history: data.history });
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value };
    setFilters(next);
    refreshList(next);
  }

  return (
    <div>
      <h1>BookNest</h1>
      <div className="meta">Quản lý mượn sách thư viện · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo phiếu mượn (đặt giữ sách)</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.memberId} onChange={(e) => setForm({ ...form, memberId: e.target.value })}>
            {members.map((member) => (
              <option key={member.id} value={member.id}>
                {member.fullName} ({member.points} điểm)
              </option>
            ))}
          </select>
          <select value={form.bookId} onChange={(e) => setForm({ ...form, bookId: e.target.value })}>
            {books.map((book) => (
              <option key={book.id} value={book.id}>
                {book.title}
              </option>
            ))}
          </select>
          <label>
            Ngày hẹn lấy <input type="date" value={form.borrowDate} onChange={(e) => setForm({ ...form, borrowDate: e.target.value })} />
          </label>
          <button type="submit">Tạo phiếu</button>
        </form>
      </div>

      <div className="card">
        <div className="filter-row">
          <select value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <select value={filters.memberId} onChange={(e) => changeFilter("memberId", e.target.value)}>
            <option value="">Tất cả thành viên</option>
            {members.map((member) => (
              <option key={member.id} value={member.id}>
                #{member.id} - {member.fullName}
              </option>
            ))}
          </select>
          <input
            placeholder="Tìm theo tên sách"
            value={filters.keyword}
            onChange={(e) => changeFilter("keyword", e.target.value)}
          />
        </div>

        {renewTarget && (
          <form className="action-panel" onSubmit={handleRenewSubmit}>
            <strong>
              Gia hạn phiếu #{renewTarget.id} – {renewTarget.book?.title} (hạn hiện tại: {renewTarget.dueDate})
            </strong>
            <div className="action-panel-row">
              <label>
                Số ngày gia hạn (1–7):
                <input
                  type="number"
                  min="1"
                  max="7"
                  step="1"
                  value={extraDaysInput}
                  onChange={(e) => setExtraDaysInput(e.target.value)}
                />
              </label>
              <button type="submit">Xác nhận gia hạn</button>
              <button type="button" className="secondary" onClick={() => setRenewTarget(null)}>
                Đóng
              </button>
            </div>
          </form>
        )}

        <table>
          <thead>
            <tr>
              <th>ID</th>
              <th>Sách</th>
              <th>Thành viên</th>
              <th>Ngày mượn</th>
              <th>Hạn trả</th>
              <th>Gia hạn</th>
              <th>Phạt</th>
              <th>Trạng thái</th>
              <th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {loans.map((loan) => (
              <tr key={loan.id}>
                <td>{loan.id}</td>
                <td>{loan.book?.title}</td>
                <td>{loan.member?.fullName}</td>
                <td>{loan.borrowDate}</td>
                <td>{loan.dueDate}</td>
                <td>{loan.renewalCount}/2 ({loan.renewedDays} ngày)</td>
                <td>{money(loan.renewalFine + loan.lateFine)}</td>
                <td>{STATUS_LABELS[loan.status] || loan.status}</td>
                <td className="actions-cell">
                  {loan.status === "RESERVED" && (
                    <button type="button" onClick={() => handlePickUp(loan.id)}>
                      Nhận sách
                    </button>
                  )}
                  {loan.status === "BORROWED" && (
                    <button type="button" onClick={() => openRenew(loan)}>
                      Gia hạn
                    </button>
                  )}
                  <button type="button" className="secondary" onClick={() => handleViewHistory(loan.id)}>
                    Lịch sử
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {historyPanel && (
        <div className="card">
          <div className="panel-header">
            <h3>
              Lịch sử gia hạn – Phiếu #{historyPanel.loan.id} ({historyPanel.loan.book?.title})
            </h3>
            <button type="button" className="secondary" onClick={() => setHistoryPanel(null)}>
              Đóng
            </button>
          </div>
          <div className="meta">
            Tổng số lần gia hạn: {historyPanel.loan.renewalCount}/2 · Tổng ngày đã gia hạn: {historyPanel.loan.renewedDays} ngày · Tổng phạt gia hạn: {money(historyPanel.loan.renewalFine)}
          </div>
          {historyPanel.history.length === 0 ? (
            <p className="empty-text">Chưa có bản ghi lịch sử gia hạn nào được lưu cho phiếu này.</p>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Lần</th>
                  <th>Hạn trả cũ</th>
                  <th>Hạn trả mới</th>
                  <th>Số ngày thêm</th>
                  <th>Phạt trễ</th>
                  <th>Ngày thực hiện</th>
                </tr>
              </thead>
              <tbody>
                {historyPanel.history.map((item, idx) => (
                  <tr key={item.id}>
                    <td>{idx + 1}</td>
                    <td>{item.oldDueDate}</td>
                    <td>{item.newDueDate}</td>
                    <td>+{item.extraDays} ngày</td>
                    <td>{money(item.fine)}</td>
                    <td>{item.createdAt}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}
    </div>
  );
}
