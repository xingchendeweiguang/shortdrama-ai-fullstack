export interface ApiResult<T> {
  code: number;
  message: string;
  data: T;
}

export interface AppDrama {
  id: number;
  title: string;
  chineseTitle?: string;
  category?: string;
  description?: string;
  coverUrl?: string;
  totalEpisodes?: number;
  weight?: number;
  enable?: boolean;
  createdAt?: string;
  updatedAt?: string;
}

export interface AppDramaSerial {
  id: number;
  dramaId: number;
  serialNumber: number;
  title: string;
  serialUrl?: string;
  videoSeconds?: number;
  isFree?: boolean;
  priceCoin?: number;
  likes?: number;
  createdAt?: string;
}

export interface CreateSerialPayload {
  dramaId: number;
  serialNumber: number;
  title: string;
  serialUrl?: string;
  videoSeconds?: number;
  isFree: boolean;
  priceCoin: number;
}

export interface AppOrderInfo {
  id: number;
  orderNo: string;
  userId: number;
  orderChannel: string;
  orderType: string;
  orderAmount: number;
  currency: string;
  coinAmount: number;
  orderStatus: number;
  refundStatus: boolean;
  unsubscriptionStatus: boolean;
  createdAt?: string;
  updatedAt?: string;
}

export interface AppUser {
  id: number;
  username: string;
  email?: string;
  role: string;
  balanceCoin: number;
  balanceBonus: number;
  memberType: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface AppRefundTicket {
  id: number;
  ticketNo: string;
  orderNo: string;
  userId: number;
  orderAmount: number;
  currency: string;
  reason: string;
  needRiskReview: boolean;
  status: 'PENDING' | 'APPROVED' | 'REJECTED';
  reviewer?: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface TimedResponse<T> {
  result: ApiResult<T>;
  durationMs: number;
  httpStatus: number;
}

const TOKEN_KEY = 'shortdrama_jwt_token';
const USER_KEY = 'shortdrama_username';

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

export function getSavedUsername(): string {
  return localStorage.getItem(USER_KEY) || '';
}

export function saveAuth(token: string, username: string) {
  localStorage.setItem(TOKEN_KEY, token);
  localStorage.setItem(USER_KEY, username);
}

export function clearAuth() {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
}

async function request<T>(path: string, options: RequestInit = {}): Promise<TimedResponse<T>> {
  const token = getToken();
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    ...(options.headers as Record<string, string> | undefined),
  };
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }

  const start = performance.now();
  const res = await fetch(`/api${path}`, {
    ...options,
    headers,
  });
  const durationMs = Math.round(performance.now() - start);

  let body: ApiResult<T>;
  try {
    body = await res.json();
  } catch {
    body = {
      code: res.status,
      message: res.status === 403 ? '权限不足或 Token 已失效 (403)' : `HTTP 错误 (${res.status})`,
      data: null as T,
    };
  }

  return {
    result: body,
    durationMs,
    httpStatus: res.status,
  };
}

export function loginApi(username: string, password: string) {
  return request<string>('/auth/login', {
    method: 'POST',
    body: JSON.stringify({ username, password }),
  });
}

export function registerApi(username: string, password: string) {
  return request<void>('/auth/register', {
    method: 'POST',
    body: JSON.stringify({ username, password }),
  });
}

export function getDramaListApi() {
  return request<AppDrama[]>('/drama/list', { method: 'GET' });
}

export function getDramaDetailApi(id: number) {
  return request<AppDrama>(`/drama/${id}`, { method: 'GET' });
}

export function createDramaApi(payload: { title: string; episodeCount: number }) {
  return request<void>('/drama/create', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function getSerialListApi(dramaId: number) {
  return request<AppDramaSerial[]>(`/drama-service/list/${dramaId}`, { method: 'GET' });
}

export function createSerialApi(payload: CreateSerialPayload) {
  return request<void>('/drama-service/list/addDramaSerial', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function getOrderListApi(params?: { orderStatus?: string; orderChannel?: string }) {
  const query = new URLSearchParams();
  if (params?.orderStatus) query.set('orderStatus', params.orderStatus);
  if (params?.orderChannel) query.set('orderChannel', params.orderChannel);
  const qs = query.toString();
  return request<AppOrderInfo[]>(`/order/list${qs ? `?${qs}` : ''}`, { method: 'GET' });
}

export function refundOrderApi(orderNo: string) {
  return request<void>(`/order/${orderNo}/refund`, { method: 'POST' });
}

export function getUserListApi() {
  return request<AppUser[]>('/user/list', { method: 'GET' });
}

export interface RefundTicketQueryParams {
  userId?: number;
  orderNo?: string;
  ticketNo?: string;
  status?: string;
  reviewer?: string;
}

export function getRefundTicketListApi(params?: RefundTicketQueryParams) {
  const body: RefundTicketQueryParams = {};
  if (params?.userId !== undefined && params.userId !== null) {
    body.userId = params.userId;
  }
  if (params?.orderNo?.trim()) body.orderNo = params.orderNo.trim();
  if (params?.ticketNo?.trim()) body.ticketNo = params.ticketNo.trim();
  if (params?.status) body.status = params.status;
  if (params?.reviewer?.trim()) body.reviewer = params.reviewer.trim();

  return request<AppRefundTicket[]>('/refund_ticket/List', {
    method: 'POST',
    body: JSON.stringify(body),
  });
}

export function approveRefundTicketApi(id: number) {
  return request<void>(`/refund_ticket/${id}/approve`, { method: 'POST' });
}

export function rejectRefundTicketApi(id: number) {
  return request<void>(`/refund_ticket/${id}/reject`, { method: 'POST' });
}

export interface AiConversation {
  id: string;
  userId: number;
  title: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface AiChatMessageItem {
  id: number;
  conversationId: string;
  role: 'USER' | 'ASSISTANT' | string;
  content: string;
  createdAt?: string;
}

export function getAiConversationsApi() {
  return request<AiConversation[]>('/ai/conversations', { method: 'GET' });
}

export function getAiMessagesApi(conversationId: string, beforeId?: number, limit = 6) {
  const query = new URLSearchParams();
  if (beforeId !== undefined) query.set('beforeId', String(beforeId));
  query.set('limit', String(limit));
  return request<AiChatMessageItem[]>(
    `/ai/conversations/${encodeURIComponent(conversationId)}/messages?${query.toString()}`,
    { method: 'GET' }
  );
}

export function deleteAiConversationApi(conversationId: string) {
  return request<string>(`/ai/conversations/${encodeURIComponent(conversationId)}`, {
    method: 'DELETE',
  });
}
