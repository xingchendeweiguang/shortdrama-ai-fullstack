import React, { useEffect, useState } from 'react';
import AgentChat from './AgentChat';
import RefundTickets from './RefundTickets';
import {
  AppDrama,
  AppDramaSerial,
  AppOrderInfo,
  AppUser,
  clearAuth,
  createDramaApi,
  createSerialApi,
  getDramaDetailApi,
  getDramaListApi,
  getOrderListApi,
  getSavedUsername,
  getSerialListApi,
  getToken,
  getUserListApi,
  loginApi,
  refundOrderApi,
  registerApi,
  saveAuth,
} from './api';

type NavTab = 'dramas' | 'serials' | 'orders' | 'users' | 'tickets' | 'agent';

export default function App() {
  const [token, setToken] = useState<string | null>(() => getToken());
  const [currentUser, setCurrentUser] = useState<string>(() => getSavedUsername());
  const [activeTab, setActiveTab] = useState<NavTab>('dramas');
  const [sidebarCollapsed, setSidebarCollapsed] = useState(false);

  // Login / Register state
  const [authMode, setAuthMode] = useState<'login' | 'register'>('login');
  const [username, setUsername] = useState('admin');
  const [password, setPassword] = useState('123456');
  const [loginError, setLoginError] = useState('');
  const [loginSuccess, setLoginSuccess] = useState('');
  const [loginLoading, setLoginLoading] = useState(false);

  // Drama list state
  const [dramas, setDramas] = useState<AppDrama[]>([]);
  const [loading, setLoading] = useState(false);
  const [lastCostMs, setLastCostMs] = useState<number | null>(null);
  const [notice, setNotice] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  // Detail drawer state
  const [detailDrama, setDetailDrama] = useState<AppDrama | null>(null);
  const [detailCostMs, setDetailCostMs] = useState<number | null>(null);

  // Create modal state
  const [showCreate, setShowCreate] = useState(false);
  const [newTitle, setNewTitle] = useState('');
  const [newEpisodes, setNewEpisodes] = useState('60');
  const [creating, setCreating] = useState(false);

  // Serial management state
  const [selectedDramaId, setSelectedDramaId] = useState<number>(1);
  const [serials, setSerials] = useState<AppDramaSerial[]>([]);
  const [serialLoading, setSerialLoading] = useState(false);
  const [showCreateSerial, setShowCreateSerial] = useState(false);
  const [serialNo, setSerialNo] = useState('4');
  const [serialTitle, setSerialTitle] = useState('');
  const [serialUrl, setSerialUrl] = useState('https://cdn.example.com/videos/new_ep.m3u8');
  const [serialSeconds, setSerialSeconds] = useState('90');
  const [serialIsFree, setSerialIsFree] = useState(false);
  const [serialPriceCoin, setSerialPriceCoin] = useState('30');
  const [creatingSerial, setCreatingSerial] = useState(false);
  const [previewSerial, setPreviewSerial] = useState<AppDramaSerial | null>(null);

  // Order center state
  const [orders, setOrders] = useState<AppOrderInfo[]>([]);
  const [orderLoading, setOrderLoading] = useState(false);
  const [filterStatus, setFilterStatus] = useState('');
  const [filterChannel, setFilterChannel] = useState('');
  const [refundingNo, setRefundingNo] = useState<string | null>(null);

  // User list state
  const [users, setUsers] = useState<AppUser[]>([]);
  const [userLoading, setUserLoading] = useState(false);

  const loadDramas = async () => {
    setLoading(true);
    setNotice(null);
    try {
      const { result, durationMs, httpStatus } = await getDramaListApi();
      setLastCostMs(durationMs);
      if (httpStatus === 200 && result.code === 200) {
        setDramas(result.data || []);
      } else {
        setNotice({ type: 'error', text: result.message || `加载失败 (${httpStatus})` });
      }
    } catch {
      setNotice({ type: 'error', text: '无法连接后端 http://localhost:8080，请确认 mvn spring-boot:run 已启动' });
    } finally {
      setLoading(false);
    }
  };

  const loadSerials = async (dramaId: number) => {
    setSerialLoading(true);
    setNotice(null);
    try {
      const { result, httpStatus } = await getSerialListApi(dramaId);
      if (httpStatus === 200 && result.code === 200) {
        setSerials(result.data || []);
      } else {
        setSerials([]);
        setNotice({ type: 'error', text: result.message || `分集接口尚未接通或报错 (${httpStatus})` });
      }
    } catch {
      setNotice({ type: 'error', text: '查询分集失败，请确认后端已启动' });
    } finally {
      setSerialLoading(false);
    }
  };

  useEffect(() => {
    if (token && (activeTab === 'dramas' || activeTab === 'serials')) {
      if (dramas.length === 0) {
        loadDramas();
      }
    }
  }, [token, activeTab]);

  useEffect(() => {
    if (token && activeTab === 'serials' && selectedDramaId) {
      loadSerials(selectedDramaId);
    }
  }, [token, activeTab, selectedDramaId]);

  const handleAuthSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoginError('');
    setLoginSuccess('');
    setLoginLoading(true);
    try {
      if (authMode === 'register') {
        const { result, httpStatus } = await registerApi(username.trim(), password);
        if (httpStatus === 200 && result.code === 200) {
          setLoginSuccess(`账号 "${username.trim()}" 注册成功！请直接点击登录。`);
          setAuthMode('login');
        } else {
          setLoginError(result.message || `注册失败 (${httpStatus})`);
        }
      } else {
        const { result, httpStatus } = await loginApi(username.trim(), password);
        if (httpStatus === 200 && result.code === 200 && result.data) {
          saveAuth(result.data, username.trim());
          setToken(result.data);
          setCurrentUser(username.trim());
        } else {
          setLoginError(result.message || `登录失败 (${httpStatus})`);
        }
      }
    } catch {
      setLoginError('无法连接后端 http://localhost:8080，请先启动 Spring Boot');
    } finally {
      setLoginLoading(false);
    }
  };

  const handleLogout = () => {
    clearAuth();
    setToken(null);
    setCurrentUser('');
    setDramas([]);
  };

  const handleViewDetail = async (id: number) => {
    setNotice(null);
    try {
      const { result, durationMs, httpStatus } = await getDramaDetailApi(id);
      if (httpStatus === 200 && result.code === 200 && result.data) {
        setDetailDrama(result.data);
        setDetailCostMs(durationMs);
      } else {
        setNotice({ type: 'error', text: result.message || '未查到该短剧详情' });
      }
    } catch {
      setNotice({ type: 'error', text: '查询详情请求失败' });
    }
  };

  const handleCreateDrama = async (e: React.FormEvent) => {
    e.preventDefault();
    setCreating(true);
    setNotice(null);
    try {
      const { result, httpStatus } = await createDramaApi({
        title: newTitle,
        episodeCount: Number(newEpisodes),
      });
      if (httpStatus === 200 && result.code === 200) {
        setShowCreate(false);
        setNewTitle('');
        setNewEpisodes('60');
        setNotice({ type: 'success', text: '新增短剧成功！已自动清理 Redis 缓存并刷新列表。' });
        await loadDramas();
      } else {
        setNotice({ type: 'error', text: result.message || `新增失败 (${httpStatus})` });
      }
    } catch {
      setNotice({ type: 'error', text: '新增请求失败' });
    } finally {
      setCreating(false);
    }
  };

  const handleCreateSerial = async (e: React.FormEvent) => {
    e.preventDefault();
    setCreatingSerial(true);
    setNotice(null);
    try {
      const { result, httpStatus } = await createSerialApi({
        dramaId: selectedDramaId,
        serialNumber: Number(serialNo),
        title: serialTitle,
        serialUrl,
        videoSeconds: Number(serialSeconds),
        isFree: serialIsFree,
        priceCoin: serialIsFree ? 0 : Number(serialPriceCoin),
      });
      if (httpStatus === 200 && result.code === 200) {
        setShowCreateSerial(false);
        setSerialTitle('');
        setSerialNo(String(Number(serialNo) + 1));
        setNotice({ type: 'success', text: '新增分集成功！' });
        await loadSerials(selectedDramaId);
      } else {
        setNotice({ type: 'error', text: result.message || `新增分集失败 (${httpStatus})` });
      }
    } catch {
      setNotice({ type: 'error', text: '新增分集请求失败' });
    } finally {
      setCreatingSerial(false);
    }
  };

  const loadOrders = async (status = filterStatus, channel = filterChannel) => {
    setOrderLoading(true);
    setNotice(null);
    try {
      const { result, httpStatus } = await getOrderListApi({
        orderStatus: status || undefined,
        orderChannel: channel || undefined,
      });
      if (httpStatus === 200 && result.code === 200) {
        setOrders(result.data || []);
      } else {
        setOrders([]);
        setNotice({ type: 'error', text: result.message || `订单接口尚未接通或报错 (${httpStatus})` });
      }
    } catch {
      setNotice({ type: 'error', text: '查询订单失败，请确认后端已启动' });
    } finally {
      setOrderLoading(false);
    }
  };

  useEffect(() => {
    if (token && activeTab === 'orders') {
      loadOrders();
      if (users.length === 0) {
        loadUsers();
      }
    }
  }, [token, activeTab, filterStatus, filterChannel]);

  const loadUsers = async () => {
    setUserLoading(true);
    setNotice(null);
    try {
      const { result, httpStatus } = await getUserListApi();
      if (httpStatus === 200 && result.code === 200) {
        setUsers(result.data || []);
      } else {
        setUsers([]);
        setNotice({ type: 'error', text: result.message || `加载用户列表失败 (${httpStatus})` });
      }
    } catch {
      setNotice({ type: 'error', text: '查询用户失败，请确认后端已启动' });
    } finally {
      setUserLoading(false);
    }
  };

  useEffect(() => {
    if (token && activeTab === 'users') {
      loadUsers();
    }
  }, [token, activeTab]);

  const handleRefund = async (orderNo: string) => {
    setRefundingNo(orderNo);
    setNotice(null);
    try {
      const { result, httpStatus } = await refundOrderApi(orderNo);
      if (httpStatus === 200 && result.code === 200) {
        setNotice({ type: 'success', text: `订单 ${orderNo} 退款成功！（已更新退款状态并扣回对应金币）` });
        await loadOrders();
      } else {
        setNotice({ type: 'error', text: result.message || `退款失败 (${httpStatus})` });
      }
    } catch {
      setNotice({ type: 'error', text: '退款请求失败' });
    } finally {
      setRefundingNo(null);
    }
  };

  if (!token) {
    return (
      <div className="login-page">
        <div className="login-card">
          <div className="login-brand">ShortDrama Admin</div>
          <div className="login-sub">
            {authMode === 'login' ? '出海短剧管理后台 · 真库 JWT 登录' : '注册新账号 · 写入 MySQL app_users'}
          </div>

          <div className="quick-fill">
            <button
              type="button"
              className={`btn ${authMode === 'login' ? 'btn-primary' : 'btn-secondary'}`}
              style={{ flex: 1, padding: '8px' }}
              onClick={() => {
                setAuthMode('login');
                setLoginError('');
              }}
            >
              账号登录
            </button>
            <button
              type="button"
              className={`btn ${authMode === 'register' ? 'btn-primary' : 'btn-secondary'}`}
              style={{ flex: 1, padding: '8px' }}
              onClick={() => {
                setAuthMode('register');
                setLoginError('');
                setLoginSuccess('');
                setUsername('');
                setPassword('');
              }}
            >
              注册新用户
            </button>
          </div>

          {authMode === 'login' && (
            <div className="quick-fill">
              <button
                type="button"
                className="quick-btn"
                onClick={() => {
                  setUsername('admin');
                  setPassword('123456');
                }}
              >
                填入管理员 (admin)
              </button>
              <button
                type="button"
                className="quick-btn"
                onClick={() => {
                  setUsername('alice');
                  setPassword('123456');
                }}
              >
                填入海外用户 (alice)
              </button>
            </div>
          )}

          {loginSuccess && <div className="alert alert-success">{loginSuccess}</div>}
          {loginError && <div className="alert alert-error">{loginError}</div>}

          <form onSubmit={handleAuthSubmit}>
            <div className="form-group">
              <label className="form-label">用户名</label>
              <input
                className="form-input"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                placeholder={authMode === 'login' ? 'admin / alice 或刚注册的账号' : '输入新用户名'}
              />
            </div>
            <div className="form-group">
              <label className="form-label">密码</label>
              <input
                className="form-input"
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="123456"
              />
            </div>
            <button className="btn btn-primary" style={{ width: '100%' }} disabled={loginLoading}>
              {loginLoading ? '提交中...' : authMode === 'login' ? '登录后台' : '立即注册'}
            </button>
          </form>
        </div>
      </div>
    );
  }

  const enabledCount = dramas.filter((d) => d.enable).length;
  const totalEpisodes = dramas.reduce((sum, d) => sum + (d.totalEpisodes || 0), 0);
  const userNameMap = new Map(users.map((u) => [u.id, u.username]));

  return (
    <div className="app-layout">
      <aside className={`sidebar ${sidebarCollapsed ? 'collapsed' : ''}`}>
        <div className="sidebar-logo">
          {!sidebarCollapsed && (
            <div className="sidebar-brand">
              ShortDrama <span className="tag">Admin</span>
            </div>
          )}
          <button
            type="button"
            className="sidebar-toggle"
            onClick={() => setSidebarCollapsed((prev) => !prev)}
            title={sidebarCollapsed ? '展开侧边栏' : '收起侧边栏'}
          >
            {sidebarCollapsed ? '»' : '«'}
          </button>
        </div>

        <button
          className={`nav-item ${activeTab === 'dramas' ? 'active' : ''}`}
          onClick={() => setActiveTab('dramas')}
          title="短剧管理"
        >
          <span className="nav-label">
            <span className="nav-icon">🎬</span>
            {!sidebarCollapsed && <span>短剧管理</span>}
          </span>
          {!sidebarCollapsed && <span className="nav-badge">{dramas.length}</span>}
        </button>

        <button
          className={`nav-item ${activeTab === 'serials' ? 'active' : ''}`}
          onClick={() => setActiveTab('serials')}
          title="分集管理"
        >
          <span className="nav-label">
            <span className="nav-icon">🎞️</span>
            {!sidebarCollapsed && <span>分集管理</span>}
          </span>
          {!sidebarCollapsed && <span className="nav-badge">{serials.length || '联调'}</span>}
        </button>

        <button
          className={`nav-item ${activeTab === 'orders' ? 'active' : ''}`}
          onClick={() => setActiveTab('orders')}
          title="订单中心"
        >
          <span className="nav-label">
            <span className="nav-icon">🧾</span>
            {!sidebarCollapsed && <span>订单中心</span>}
          </span>
          {!sidebarCollapsed && <span className="nav-badge">{orders.length || '联调'}</span>}
        </button>

        <button
          className={`nav-item ${activeTab === 'users' ? 'active' : ''}`}
          onClick={() => setActiveTab('users')}
          title="用户管理"
        >
          <span className="nav-label">
            <span className="nav-icon">👤</span>
            {!sidebarCollapsed && <span>用户管理</span>}
          </span>
          {!sidebarCollapsed && <span className="nav-badge">{users.length || '余额'}</span>}
        </button>

        <button
          className={`nav-item ${activeTab === 'tickets' ? 'active' : ''}`}
          onClick={() => setActiveTab('tickets')}
          title="退款工单审批"
        >
          <span className="nav-label">
            <span className="nav-icon">🛡️</span>
            {!sidebarCollapsed && <span>退款工单审批</span>}
          </span>
          {!sidebarCollapsed && <span className="nav-badge">HITL</span>}
        </button>

        <button
          className={`nav-item ${activeTab === 'agent' ? 'active' : ''}`}
          onClick={() => setActiveTab('agent')}
          title="AI 客服 Agent"
        >
          <span className="nav-label">
            <span className="nav-icon">🤖</span>
            {!sidebarCollapsed && <span>AI 客服 Agent</span>}
          </span>
          {!sidebarCollapsed && <span className="nav-badge">RAG+FC</span>}
        </button>

        <div className="sidebar-footer">
          <div className="user-pill">
            {!sidebarCollapsed && <span>当前账号：{currentUser}</span>}
            <button className="logout-btn" onClick={handleLogout} title="退出登录">
              {sidebarCollapsed ? '退' : '退出'}
            </button>
          </div>
        </div>
      </aside>

      <main className="main-content">
        {activeTab === 'dramas' && (
          <>
            <div className="page-header">
              <div>
                <div className="page-title">短剧管理（真实 MySQL + Redis 缓存）</div>
                <div className="page-desc">
                  连续点击「刷新列表」可直观对比：首次查 MySQL vs 二次命中 Redis 缓存耗时
                </div>
              </div>
              <div className="header-actions">
                <button className="btn btn-secondary" onClick={loadDramas} disabled={loading}>
                  {loading ? '加载中...' : '刷新列表'}
                </button>
                <button className="btn btn-primary" onClick={() => setShowCreate(true)}>
                  + 新增短剧
                </button>
              </div>
            </div>

            {notice && (
              <div className={`alert ${notice.type === 'success' ? 'alert-success' : 'alert-error'}`}>
                <span>{notice.text}</span>
                <button
                  style={{ border: 'none', background: 'transparent', cursor: 'pointer', fontWeight: 700 }}
                  onClick={() => setNotice(null)}
                >
                  ✕
                </button>
              </div>
            )}

            <div className="stats-grid">
              <div className="stat-card">
                <div className="stat-label">库内短剧总数</div>
                <div className="stat-value">{dramas.length}</div>
                <div className="stat-sub">MySQL · app_drama</div>
              </div>
              <div className="stat-card">
                <div className="stat-label">在架短剧数</div>
                <div className="stat-value">{enabledCount}</div>
                <div className="stat-sub">enable = 1</div>
              </div>
              <div className="stat-card">
                <div className="stat-label">累计总集数</div>
                <div className="stat-value">{totalEpisodes}</div>
                <div className="stat-sub">全站剧目汇总</div>
              </div>
              <div className="stat-card">
                <div className="stat-label">最近一次列表接口耗时</div>
                <div className="stat-value">{lastCostMs !== null ? `${lastCostMs} ms` : '-'}</div>
                <div className="stat-sub">GET /drama/list</div>
              </div>
            </div>

            <div className="panel">
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>ID</th>
                      <th>剧名（英文 / 中文）</th>
                      <th>题材</th>
                      <th>总集数</th>
                      <th>权重</th>
                      <th>状态</th>
                      <th>操作</th>
                    </tr>
                  </thead>
                  <tbody>
                    {dramas.map((d) => (
                      <tr key={d.id}>
                        <td>#{d.id}</td>
                        <td>
                          <div className="drama-title">{d.title}</div>
                          {d.chineseTitle && <div className="drama-cn">{d.chineseTitle}</div>}
                        </td>
                        <td>
                          <span className="badge badge-cat">{d.category || 'Romance'}</span>
                        </td>
                        <td>{d.totalEpisodes ?? 0} 集</td>
                        <td>{d.weight ?? 0}</td>
                        <td>
                          <span className={`badge ${d.enable ? 'badge-on' : 'badge-off'}`}>
                            {d.enable ? '上架中' : '已下架'}
                          </span>
                        </td>
                        <td>
                          <button className="btn btn-link" onClick={() => handleViewDetail(d.id)}>
                            查看详情
                          </button>
                        </td>
                      </tr>
                    ))}
                    {dramas.length === 0 && !loading && (
                      <tr>
                        <td colSpan={7} style={{ textAlign: 'center', color: '#94a3b8', padding: '32px' }}>
                          暂无短剧数据
                        </td>
                      </tr>
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          </>
        )}

        {activeTab === 'serials' && (
          <>
            <div className="page-header">
              <div>
                <div className="page-title">分集管理（app_drama_serial）</div>
                <div className="page-desc">
                  接口契约：GET /serial/list?dramaId=1 &amp; POST /serial/create（限 ADMIN）
                </div>
              </div>
              <div className="header-actions" style={{ alignItems: 'center' }}>
                <select
                  className="form-input"
                  style={{ width: 260 }}
                  value={selectedDramaId}
                  onChange={(e) => setSelectedDramaId(Number(e.target.value))}
                >
                  {dramas.map((d) => (
                    <option key={d.id} value={d.id}>
                      #{d.id} {d.title} ({d.chineseTitle || '无中文名'})
                    </option>
                  ))}
                  {dramas.length === 0 && <option value={1}>#1 默认短剧</option>}
                </select>
                <button
                  className="btn btn-secondary"
                  onClick={() => loadSerials(selectedDramaId)}
                  disabled={serialLoading}
                >
                  {serialLoading ? '加载中...' : '刷新分集'}
                </button>
                <button className="btn btn-primary" onClick={() => setShowCreateSerial(true)}>
                  + 新增分集
                </button>
              </div>
            </div>

            {notice && (
              <div className={`alert ${notice.type === 'success' ? 'alert-success' : 'alert-error'}`}>
                <span>{notice.text}</span>
                <button
                  style={{ border: 'none', background: 'transparent', cursor: 'pointer', fontWeight: 700 }}
                  onClick={() => setNotice(null)}
                >
                  ✕
                </button>
              </div>
            )}

            <div className="panel">
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>集数</th>
                      <th>分集标题</th>
                      <th>视频时长</th>
                      <th>付费策略</th>
                      <th>解锁金币</th>
                      <th>点赞数</th>
                      <th>视频试播</th>
                    </tr>
                  </thead>
                  <tbody>
                    {serials.map((s) => (
                      <tr key={s.id}>
                        <td>
                          <strong>第 {s.serialNumber} 集</strong>
                        </td>
                        <td>{s.title}</td>
                        <td>{s.videoSeconds ?? 0} 秒</td>
                        <td>
                          <span className={`badge ${s.isFree ? 'badge-on' : 'badge-cat'}`}>
                            {s.isFree ? '免费引流' : '金币解锁'}
                          </span>
                        </td>
                        <td>{s.isFree ? '0' : `${s.priceCoin ?? 0} 金币`}</td>
                        <td>{(s.likes ?? 0).toLocaleString()}</td>
                        <td>
                          {s.serialUrl ? (
                            <button className="btn btn-link" onClick={() => setPreviewSerial(s)}>
                              ▶ 试播预览
                            </button>
                          ) : (
                            '-'
                          )}
                        </td>
                      </tr>
                    ))}
                    {serials.length === 0 && !serialLoading && (
                      <tr>
                        <td colSpan={7} style={{ textAlign: 'center', color: '#94a3b8', padding: '32px' }}>
                          当前短剧暂无分集数据（或后端 GET /serial/list 尚未实现）
                        </td>
                      </tr>
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          </>
        )}

        {activeTab === 'orders' && (
          <>
            <div className="page-header">
              <div>
                <div className="page-title">订单中心（app_order_info · 出海多渠道支付）</div>
                <div className="page-desc">
                  接口契约：GET /order/list?orderStatus=&amp;orderChannel= &amp; POST /order/&#123;orderNo&#125;/refund（限 ADMIN）
                </div>
              </div>
              <div className="header-actions" style={{ alignItems: 'center' }}>
                <select
                  className="form-input"
                  style={{ width: 150 }}
                  value={filterChannel}
                  onChange={(e) => setFilterChannel(e.target.value)}
                >
                  <option value="">全部渠道</option>
                  <option value="apple_pay">Apple Pay</option>
                  <option value="google_pay">Google Pay</option>
                  <option value="stripe">Stripe</option>
                  <option value="paypal">PayPal</option>
                </select>
                <select
                  className="form-input"
                  style={{ width: 140 }}
                  value={filterStatus}
                  onChange={(e) => setFilterStatus(e.target.value)}
                >
                  <option value="">全部状态</option>
                  <option value="1">已付款</option>
                  <option value="0">未付款</option>
                </select>
                <button className="btn btn-secondary" onClick={() => loadOrders()} disabled={orderLoading}>
                  {orderLoading ? '加载中...' : '刷新订单'}
                </button>
              </div>
            </div>

            {notice && (
              <div className={`alert ${notice.type === 'success' ? 'alert-success' : 'alert-error'}`}>
                <span>{notice.text}</span>
                <button
                  style={{ border: 'none', background: 'transparent', cursor: 'pointer', fontWeight: 700 }}
                  onClick={() => setNotice(null)}
                >
                  ✕
                </button>
              </div>
            )}

            <div className="panel">
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>订单号</th>
                      <th>用户</th>
                      <th>支付渠道</th>
                      <th>类型</th>
                      <th>金额</th>
                      <th>到账金币</th>
                      <th>支付状态</th>
                      <th>退款 / 退订</th>
                      <th>下单时间</th>
                      <th>操作</th>
                    </tr>
                  </thead>
                  <tbody>
                    {orders.map((o) => (
                      <tr key={o.id}>
                        <td>
                          <strong>{o.orderNo}</strong>
                        </td>
                        <td>
                          <strong>{userNameMap.get(o.userId) || `用户 #${o.userId}`}</strong>
                          <div style={{ fontSize: 11, color: '#94a3b8' }}>#{o.userId}</div>
                        </td>
                        <td>
                          <span className="badge badge-cat">{o.orderChannel}</span>
                        </td>
                        <td>{o.orderType === 'SUBSCRIPTION' ? '会员订阅' : '金币充值'}</td>
                        <td>
                          ${o.orderAmount} {o.currency}
                        </td>
                        <td>{o.coinAmount > 0 ? `+${o.coinAmount}` : '-'}</td>
                        <td>
                          <span className={`badge ${o.orderStatus === 1 ? 'badge-on' : 'badge-off'}`}>
                            {o.orderStatus === 1 ? '已付款' : '未付款'}
                          </span>
                        </td>
                        <td>
                          {o.refundStatus ? (
                            <span className="badge" style={{ background: '#fee2e2', color: '#991b1b' }}>
                              已退款
                            </span>
                          ) : o.unsubscriptionStatus ? (
                            <span className="badge badge-off">已取消订阅</span>
                          ) : (
                            <span style={{ color: '#94a3b8', fontSize: 12 }}>正常</span>
                          )}
                        </td>
                        <td style={{ fontSize: 12, color: '#64748b' }}>{o.createdAt || '-'}</td>
                        <td>
                          {o.orderStatus === 1 && !o.refundStatus ? (
                            <button
                              className="btn btn-link"
                              style={{ color: '#dc2626' }}
                              disabled={refundingNo === o.orderNo}
                              onClick={() => handleRefund(o.orderNo)}
                            >
                              {refundingNo === o.orderNo ? '处理中...' : '申请退款'}
                            </button>
                          ) : (
                            <span style={{ color: '#cbd5e1', fontSize: 12 }}>—</span>
                          )}
                        </td>
                      </tr>
                    ))}
                    {orders.length === 0 && !orderLoading && (
                      <tr>
                        <td colSpan={10} style={{ textAlign: 'center', color: '#94a3b8', padding: '32px' }}>
                          暂无订单数据（或后端 GET /order/list 尚未实现）
                        </td>
                      </tr>
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          </>
        )}

        {activeTab === 'users' && (
          <>
            <div className="page-header">
              <div>
                <div className="page-title">用户管理（app_users · 钱包余额与会员）</div>
                <div className="page-desc">
                  在「订单中心」点退款后，可切到这里刷新观察用户充值金币（balance_coin）实时扣减效果
                </div>
              </div>
              <div className="header-actions">
                <button className="btn btn-secondary" onClick={loadUsers} disabled={userLoading}>
                  {userLoading ? '加载中...' : '刷新用户'}
                </button>
              </div>
            </div>

            {notice && (
              <div className={`alert ${notice.type === 'success' ? 'alert-success' : 'alert-error'}`}>
                <span>{notice.text}</span>
                <button
                  style={{ border: 'none', background: 'transparent', cursor: 'pointer', fontWeight: 700 }}
                  onClick={() => setNotice(null)}
                >
                  ✕
                </button>
              </div>
            )}

            <div className="panel">
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>ID</th>
                      <th>用户名</th>
                      <th>角色</th>
                      <th>充值金币</th>
                      <th>赠送金币</th>
                      <th>会员类型</th>
                      <th>邮箱</th>
                      <th>注册时间</th>
                    </tr>
                  </thead>
                  <tbody>
                    {users.map((u) => (
                      <tr key={u.id}>
                        <td>#{u.id}</td>
                        <td>
                          <strong>{u.username}</strong>
                        </td>
                        <td>
                          <span className={`badge ${u.role === 'ADMIN' ? 'badge-cat' : 'badge-on'}`}>
                            {u.role}
                          </span>
                        </td>
                        <td>
                          <strong style={{ color: '#d97706' }}>{u.balanceCoin ?? 0}</strong>
                        </td>
                        <td>{u.balanceBonus ?? 0}</td>
                        <td>
                          <span className={`badge ${u.memberType && u.memberType !== 'NONE' ? 'badge-on' : 'badge-off'}`}>
                            {u.memberType || 'NONE'}
                          </span>
                        </td>
                        <td style={{ fontSize: 12, color: '#64748b' }}>{u.email || '-'}</td>
                        <td style={{ fontSize: 12, color: '#64748b' }}>{u.createdAt || '-'}</td>
                      </tr>
                    ))}
                    {users.length === 0 && !userLoading && (
                      <tr>
                        <td colSpan={8} style={{ textAlign: 'center', color: '#94a3b8', padding: '32px' }}>
                          暂无用户数据
                        </td>
                      </tr>
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          </>
        )}

        {activeTab === 'tickets' && <RefundTickets />}

        {activeTab === 'agent' && <AgentChat />}
      </main>

      {/* 新增短剧弹窗 */}
      {showCreate && (
        <div className="overlay" onClick={() => setShowCreate(false)}>
          <div className="modal" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ marginBottom: 16 }}>新增短剧（POST /drama/create）</h3>
            <form onSubmit={handleCreateDrama}>
              <div className="form-group">
                <label className="form-label">短剧标题（可测试留空触发 @NotBlank 校验）</label>
                <input
                  className="form-input"
                  value={newTitle}
                  onChange={(e) => setNewTitle(e.target.value)}
                  placeholder="例如：CEO's Hidden Daughter"
                />
              </div>
              <div className="form-group">
                <label className="form-label">总集数（可测试填 0 触发 @Min(1) 校验）</label>
                <input
                  className="form-input"
                  type="number"
                  value={newEpisodes}
                  onChange={(e) => setNewEpisodes(e.target.value)}
                />
              </div>
              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 10 }}>
                <button type="button" className="btn btn-secondary" onClick={() => setShowCreate(false)}>
                  取消
                </button>
                <button type="submit" className="btn btn-primary" disabled={creating}>
                  {creating ? '提交中...' : '确认新增'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* 新增分集弹窗 */}
      {showCreateSerial && (
        <div className="overlay" onClick={() => setShowCreateSerial(false)}>
          <div className="modal" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ marginBottom: 16 }}>新增分集（POST /serial/create）</h3>
            <form onSubmit={handleCreateSerial}>
              <div className="form-group">
                <label className="form-label">第几集（serialNumber）</label>
                <input
                  className="form-input"
                  type="number"
                  value={serialNo}
                  onChange={(e) => setSerialNo(e.target.value)}
                />
              </div>
              <div className="form-group">
                <label className="form-label">分集标题（title）</label>
                <input
                  className="form-input"
                  value={serialTitle}
                  onChange={(e) => setSerialTitle(e.target.value)}
                  placeholder="例如：Episode 4: Midnight Truth"
                />
              </div>
              <div className="form-group">
                <label className="form-label">视频地址（serialUrl）</label>
                <input
                  className="form-input"
                  value={serialUrl}
                  onChange={(e) => setSerialUrl(e.target.value)}
                />
              </div>
              <div className="form-group" style={{ display: 'flex', gap: 12 }}>
                <div style={{ flex: 1 }}>
                  <label className="form-label">时长/秒</label>
                  <input
                    className="form-input"
                    type="number"
                    value={serialSeconds}
                    onChange={(e) => setSerialSeconds(e.target.value)}
                  />
                </div>
                <div style={{ flex: 1 }}>
                  <label className="form-label">解锁金币（priceCoin）</label>
                  <input
                    className="form-input"
                    type="number"
                    disabled={serialIsFree}
                    value={serialIsFree ? '0' : serialPriceCoin}
                    onChange={(e) => setSerialPriceCoin(e.target.value)}
                  />
                </div>
              </div>
              <div className="form-group">
                <label style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: 13, cursor: 'pointer' }}>
                  <input
                    type="checkbox"
                    checked={serialIsFree}
                    onChange={(e) => setSerialIsFree(e.target.checked)}
                  />
                  设为免费引流集（isFree = true）
                </label>
              </div>
              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 10 }}>
                <button type="button" className="btn btn-secondary" onClick={() => setShowCreateSerial(false)}>
                  取消
                </button>
                <button type="submit" className="btn btn-primary" disabled={creatingSerial}>
                  {creatingSerial ? '提交中...' : '确认新增'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* 视频试播弹窗 */}
      {previewSerial && (
        <div className="overlay" onClick={() => setPreviewSerial(null)}>
          <div className="modal" style={{ maxWidth: 640 }} onClick={(e) => e.stopPropagation()}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 14 }}>
              <h3>
                第 {previewSerial.serialNumber} 集 · {previewSerial.title}
              </h3>
              <button className="btn btn-secondary" onClick={() => setPreviewSerial(null)}>
                关闭
              </button>
            </div>
            <video
              key={previewSerial.serialUrl}
              src={previewSerial.serialUrl}
              controls
              autoPlay
              style={{ width: '100%', borderRadius: 10, background: '#000', maxHeight: 360 }}
            />
            <div style={{ marginTop: 10, fontSize: 12, color: '#64748b', wordBreak: 'break-all' }}>
              源地址：{previewSerial.serialUrl}
            </div>
          </div>
        </div>
      )}

      {/* 详情抽屉 */}
      {detailDrama && (
        <div className="drawer-overlay" onClick={() => setDetailDrama(null)}>
          <div className="drawer" onClick={(e) => e.stopPropagation()}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 18 }}>
              <h3>短剧详情（#{detailDrama.id}）</h3>
              <button className="btn btn-secondary" onClick={() => setDetailDrama(null)}>
                关闭
              </button>
            </div>
            {detailCostMs !== null && (
              <div className="alert alert-success">
                GET /drama/{detailDrama.id} 响应耗时：{detailCostMs} ms
              </div>
            )}
            <div className="detail-row">
              <div className="detail-label">英文标题</div>
              <div className="detail-value">{detailDrama.title}</div>
            </div>
            <div className="detail-row">
              <div className="detail-label">中文标题</div>
              <div className="detail-value">{detailDrama.chineseTitle || '-'}</div>
            </div>
            <div className="detail-row">
              <div className="detail-label">题材分类</div>
              <div className="detail-value">{detailDrama.category || '-'}</div>
            </div>
            <div className="detail-row">
              <div className="detail-label">总集数 / 权重</div>
              <div className="detail-value">
                {detailDrama.totalEpisodes ?? 0} 集 · 权重 {detailDrama.weight ?? 0}
              </div>
            </div>
            <div className="detail-row">
              <div className="detail-label">剧情简介（未来给 AI 客服 RAG 检索用）</div>
              <div className="detail-value">{detailDrama.description || '暂无简介'}</div>
            </div>
            <div className="detail-row">
              <div className="detail-label">创建时间</div>
              <div className="detail-value">{detailDrama.createdAt || '-'}</div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
