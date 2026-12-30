import React, { useState, useRef, useEffect } from "react";
import { Avatar, Button, Card, Input, Popconfirm, Space, Spin, Tag, message as antdMessage } from "antd";
import ReactMarkdown from "react-markdown";
import remarkGfm from "remark-gfm";
import {
    AiConversation,
    deleteAiConversationApi,
    getAiConversationsApi,
    getAiMessagesApi,
    getToken,
} from "./api";

interface TraceMeta {
    traceId: string,
    intent: string,
    routeMs: number,
    ragMs: number,
    ttftMs: number,
    totalMs: number,
    chars: number,
    sources: string[]

}

interface ChatMessage {
    id?: number; // 数据库自增主键（用于游标分页 beforeId）
    role: 'user' | 'assistant';
    content: string;
    meta?: TraceMeta;
}

const PAGE_SIZE = 6; // 每页拉 6 条（约 3 轮问答），方便立刻体验顶部「展开更多历史」游标分页！

const WELCOME_MSG: ChatMessage = {
    role: 'assistant',
    content: '你好！我是 **ShortDrama 智能客服与运营助手**，已接入真实数据库与运营 SOP 知识库，可以帮你：\n- 查询用户钱包余额与历史订单\n- 检索短剧信息与运营/风控 SOP 规范\n- 核验订单并提交 **待管理员审批的退款工单（HITL）**\n- 统计各支付渠道营收与退款率数据'
};

const createConvId = () =>
    `conv-${typeof crypto !== 'undefined' && crypto.randomUUID ? crypto.randomUUID() : Date.now()}`;

export default function AgentChat() {
    const [conversations, setConversations] = useState<AiConversation[]>([]);
    const [loadingConvs, setLoadingConvs] = useState(false);

    const [conversationId, setConversationId] = useState<string>(createConvId);
    const [messages, setMessages] = useState<ChatMessage[]>([WELCOME_MSG]);
    const [hasMore, setHasMore] = useState(false);
    const [loadingMore, setLoadingMore] = useState(false);

    const [input, setInput] = useState("");
    const [streaming, setStreaming] = useState(false);
    const abortRef = useRef<AbortController | null>(null);
    const msgBoxRef = useRef<HTMLDivElement | null>(null);

    // 1. 拉取左侧历史会话目录
    const fetchConversations = async (autoSelectFirst = false) => {
        setLoadingConvs(true);
        try {
            const { result } = await getAiConversationsApi();
            if (result.code !== 200) throw new Error(result.message || '加载失败');
            const list = result.data || [];
            setConversations(list);
            // 首次打开或切 Tab 回来时，自动恢复最近聊过的那个会话（彻底解决切页失忆！）
            if (autoSelectFirst && list.length > 0) {
                await selectConversation(list[0].id);
            }
        } catch (err: any) {
            antdMessage.error(err.message || '加载历史会话失败');
        } finally {
            setLoadingConvs(false);
        }
    };

    // 2. 选中某个历史会话：拉取最新一页消息（beforeId 不传）
    const selectConversation = async (convId: string) => {
        if (streaming) return;
        setConversationId(convId);
        setLoadingMore(true);
        try {
            const { result } = await getAiMessagesApi(convId, undefined, PAGE_SIZE);
            if (result.code !== 200) throw new Error(result.message || '加载失败');
            const rows = result.data || [];
            if (rows.length === 0) {
                setMessages([WELCOME_MSG]);
                setHasMore(false);
            } else {
                setMessages(
                    rows.map((r) => ({
                        id: r.id,
                        role: r.role.toUpperCase() === 'USER' ? 'user' : 'assistant',
                        content: r.content,
                    }))
                );
                // 如果刚好满一页（6条），说明可能还有更早的历史，显示顶部「展开更多」
                setHasMore(rows.length === PAGE_SIZE);
            }
        } catch (err: any) {
            antdMessage.error(err.message || '加载历史消息失败');
        } finally {
            setLoadingMore(false);
        }
    };

    // 3. 顶部游标分页：把当前最老那条消息的 id 作为 beforeId 往前翻更早的历史
    const handleLoadMore = async () => {
        if (loadingMore || !hasMore) return;
        const oldestMsg = messages.find((m) => m.id !== undefined);
        if (!oldestMsg?.id) return;

        setLoadingMore(true);
        const box = msgBoxRef.current;
        const prevScrollHeight = box ? box.scrollHeight : 0; // 记录加载前总高度，防滚动条乱跳

        try {
            const { result } = await getAiMessagesApi(conversationId, oldestMsg.id, PAGE_SIZE);
            if (result.code !== 200) throw new Error(result.message || '加载失败');
            const olderRows = result.data || [];
            if (olderRows.length === 0) {
                setHasMore(false);
                return;
            }
            const olderMsgs: ChatMessage[] = olderRows.map((r) => ({
                id: r.id,
                role: r.role.toUpperCase() === 'USER' ? 'user' : 'assistant',
                content: r.content,
            }));
            // 把更早的历史拼在最前面
            setMessages((prev) => [...olderMsgs, ...prev]);
            setHasMore(olderRows.length === PAGE_SIZE);

            // 下一帧恢复相对滚动位置（大厂聊天页标配体验：加载历史后当前视线不跳动！）
            requestAnimationFrame(() => {
                if (box) {
                    box.scrollTop = box.scrollHeight - prevScrollHeight;
                }
            });
        } catch (err: any) {
            antdMessage.error(err.message || '加载更多历史失败');
        } finally {
            setLoadingMore(false);
        }
    };

    // 4. 删除历史会话
    const handleDeleteConversation = async (convId: string) => {
        try {
            const { result } = await deleteAiConversationApi(convId);
            if (result.code !== 200) throw new Error(result.message || '删除失败');
            antdMessage.success('会话已删除');
            const nextList = conversations.filter((c) => c.id !== convId);
            setConversations(nextList);
            if (convId === conversationId) {
                if (nextList.length > 0) {
                    await selectConversation(nextList[0].id);
                } else {
                    handleNewChat();
                }
            }
        } catch (err: any) {
            antdMessage.error(err.message || '删除失败');
        }
    };

    // 页面挂载时（包括从其他 Tab 切回来），自动拉历史并恢复最近会话
    useEffect(() => {
        fetchConversations(true);
    }, []);

    const handleStop = () => {
        abortRef.current?.abort();
    };

    const handleSend = async () => {
        const question = input.trim();
        if (!question || streaming) return;

        setInput('');
        setStreaming(true);
        // 如果当前只有欢迎语，清空欢迎语再开始真正对话
        setMessages((prev) => {
            const base = prev.length === 1 && prev[0] === WELCOME_MSG ? [] : prev;
            return [...base, { role: 'user', content: question }, { role: 'assistant', content: '' }];
        });

        const controller = new AbortController();
        abortRef.current = controller;

        try {
            const token = getToken();
            const res = await fetch(
                `/api/ai/chat/stream?message=${encodeURIComponent(question)}&conversationId=${encodeURIComponent(conversationId)}`,
                {
                    signal: controller.signal,
                    headers: token ? { Authorization: `Bearer ${token}` } : {},
                }
            );
            if (res.status === 429) {
                throw new Error('您的提问过于频繁（每分钟最多 10 次），请 1 分钟后再试。');
            }
            if (!res.ok || !res.body) {
                throw new Error(`请求失败:${res.status}`);
            }

            const reader = res.body.getReader();
            const decoder = new TextDecoder("utf-8");
            let buffer = '';

            while (true) {
                const { value, done } = await reader.read();
                if (done) break;

                const text = decoder.decode(value, { stream: true });
                buffer += text;
                const lines = buffer.split(/\r?\n\r?\n/);
                buffer = lines.pop() || '';

                for (const line of lines) {
                    const dataLines = line
                        .split(/\r?\n/)
                        .filter((l) => l.startsWith('data:'))
                        .map((l) => l.slice(5));
                    if (dataLines.length === 0) continue;
                    const chunk = dataLines.join('\n');
                    let text = "";
                    if (chunk.startsWith('__META__')) {
                        try {
                            const meta: TraceMeta = JSON.parse(chunk.slice(8));
                            console.log('[AI-FE] 📊 收到后端观测元数据:', meta);
                            setMessages((prev) => {
                                const next = [...prev];
                                const last = next[next.length - 1];
                                next[next.length - 1] = { ...last, meta };
                                return next;
                            });
                        } catch (e) {
                            console.warn('解析元数据失败:', e);
                        }
                        continue
                    }
                    setMessages((prev) => {
                        const next = [...prev];
                        const last = next[next.length - 1];
                        next[next.length - 1] = { ...last, content: last.content + chunk };
                        return next;
                    });
                }
            }
            // 对话完成后刷新左侧历史目录（新会话出现 + 刚聊过的会话置顶）
            fetchConversations(false);
        } catch (err: any) {
            if (err.name === 'AbortError') return;
            setMessages((prev) => {
                const next = [...prev];
                next[next.length - 1] = { role: 'assistant', content: `出错了：${err.message}` };
                return next;
            });
        } finally {
            setStreaming(false);
            abortRef.current = null;
        }
    };

    const quickPrompts = [
        '帮我查一下 2 号用户的钱包余额和历史订单，顺便告诉我库里有哪些霸总剧',
        '请帮订单 ORD202612100001 申请退款，原因：用户误充值金币',
        '帮我复盘一下目前各支付渠道的营收和退款率，结合运营 SOP 给我风控建议',
        '北美区 Apple Pay 充值 20 分钟还没到账怎么处理？单笔超过 50 美元退款有什么规定？',
    ];

    const handleNewChat = () => {
        if (streaming) return;
        setConversationId(createConvId());
        setMessages([WELCOME_MSG]);
        setHasMore(false);
    };

    return (
        <div style={{ display: 'flex', gap: 12, maxWidth: 1440, margin: '0 auto' }}>
            {/* 左侧：历史会话目录栏（DeepSeek 同款） */}
            <Card
                title="历史会话"
                size="small"
                extra={
                    <Button size="small" type="primary" disabled={streaming} onClick={handleNewChat}>
                        + 新会话
                    </Button>
                }
                style={{ width: 250, flexShrink: 0 }}
                styles={{ body: { padding: 8, height: 'calc(100vh - 155px)', overflowY: 'auto' } }}
            >
                {loadingConvs && conversations.length === 0 ? (
                    <div style={{ textAlign: 'center', padding: 24 }}>
                        <Spin size="small" />
                    </div>
                ) : conversations.length === 0 ? (
                    <div style={{ color: '#9ca3af', textAlign: 'center', padding: 20, fontSize: 13 }}>
                        暂无历史对话
                    </div>
                ) : (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                        {conversations.map((conv) => {
                            const active = conv.id === conversationId;
                            return (
                                <div
                                    key={conv.id}
                                    onClick={() => selectConversation(conv.id)}
                                    style={{
                                        padding: '8px 10px',
                                        borderRadius: 6,
                                        cursor: streaming ? 'not-allowed' : 'pointer',
                                        background: active ? '#e6f4ff' : '#fafafa',
                                        border: active ? '1px solid #91caff' : '1px solid transparent',
                                        display: 'flex',
                                        alignItems: 'center',
                                        justifyContent: 'space-between',
                                        gap: 6,
                                    }}
                                >
                                    <div
                                        title={conv.title}
                                        style={{
                                            fontSize: 13,
                                            color: active ? '#1677ff' : '#374151',
                                            fontWeight: active ? 600 : 400,
                                            overflow: 'hidden',
                                            textOverflow: 'ellipsis',
                                            whiteSpace: 'nowrap',
                                            flex: 1,
                                        }}
                                    >
                                        {conv.title}
                                    </div>
                                    <Popconfirm
                                        title="确定删除这条历史会话？"
                                        onConfirm={(e) => {
                                            e?.stopPropagation();
                                            handleDeleteConversation(conv.id);
                                        }}
                                        onCancel={(e) => e?.stopPropagation()}
                                    >
                                        <Button
                                            type="text"
                                            size="small"
                                            danger
                                            disabled={streaming}
                                            onClick={(e) => e.stopPropagation()}
                                            style={{ padding: '0 4px', height: 22 }}
                                        >
                                            删
                                        </Button>
                                    </Popconfirm>
                                </div>
                            );
                        })}
                    </div>
                )}
            </Card>

            {/* 右侧：主聊天窗口 */}
            <Card
                title={
                    <Space>
                        <span>ShortDrama AI 客服与运营助手</span>
                        <Tag color="blue">RAG + Function Calling + SSE</Tag>
                        <Tag color="geekblue">会话: {conversationId.slice(-6)}</Tag>
                        {streaming && <Tag color="processing">正在生成中...</Tag>}
                    </Space>
                }
                style={{ flex: 1, minWidth: 0 }}
            >
                {/* 消息列表区 */}
                <div
                    ref={msgBoxRef}
                    style={{
                        height: 'calc(100vh - 255px)',
                        minHeight: 480,
                        overflowY: 'auto',
                        padding: '12px 16px',
                        background: '#f8fafc',
                        borderRadius: 8,
                        marginBottom: 12,
                        display: 'flex',
                        flexDirection: 'column',
                        gap: 14,
                    }}
                >
                    {/* 顶部游标分页加载更多按钮 */}
                    {hasMore && (
                        <div style={{ textAlign: 'center', marginBottom: 4 }}>
                            <Button size="small" loading={loadingMore} onClick={handleLoadMore}>
                                ↑ 展开更多历史记录
                            </Button>
                        </div>
                    )}

                    {messages.map((msg, idx) => {
                        const isUser = msg.role === 'user';
                        const isLastAssistant = !isUser && idx === messages.length - 1;
                        return (
                            <div
                                key={msg.id ?? `tmp-${idx}`}
                                style={{
                                    display: 'flex',
                                    justifyContent: isUser ? 'flex-end' : 'flex-start',
                                    alignItems: 'flex-start',
                                    gap: 10,
                                }}
                            >
                                {!isUser && (
                                    <Avatar style={{ backgroundColor: '#1677ff', flexShrink: 0 }}>
                                        AI
                                    </Avatar>
                                )}
                                <div
                                    style={{
                                        maxWidth: '88%',
                                        padding: '10px 14px',
                                        borderRadius: 10,
                                        background: isUser ? '#1677ff' : '#ffffff',
                                        color: isUser ? '#ffffff' : '#1f2937',
                                        boxShadow: '0 1px 2px rgba(0,0,0,0.06)',
                                        whiteSpace: isUser ? 'pre-wrap' : 'normal',
                                        wordBreak: 'break-word',
                                        lineHeight: 1.65,
                                    }}
                                >
                                    {isUser ? (
                                        msg.content
                                    ) : msg.content ? (
                                        <div className="markdown-body">
                                            <ReactMarkdown remarkPlugins={[remarkGfm]}>
                                                {msg.content}
                                            </ReactMarkdown>
                                        </div>
                                    ) : isLastAssistant && streaming ? (
                                        '思考中...'
                                    ) : (
                                        ''
                                    )}
                                    {!isUser && msg.meta && (
                                        <div style={{ marginTop: 10, paddingTop: 8, borderTop: '1px solid #f0f0f0', fontSize: 12, color: '#6b7280' }}>
                                            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 10 }}>
                                                <span>🧭 意图: <b>{msg.meta.intent}</b></span>
                                                <span>⚡ 首字: {msg.meta.ttftMs > 0 ? `${(msg.meta.ttftMs / 1000).toFixed(2)}s` : '-'}</span>
                                                <span>⏱️ 总耗时: {(msg.meta.totalMs / 1000).toFixed(2)}s</span>
                                                <span>🔍 RAG: {msg.meta.ragMs}ms</span>
                                                <span>🔢 约 {Math.round(msg.meta.chars * 0.7)} Token</span>
                                                <span style={{ color: '#9ca3af' }}>trace: {msg.meta.traceId}</span>
                                            </div>
                                            {msg.meta.sources && msg.meta.sources.length > 0 && (
                                                <details style={{ marginTop: 6 }}>
                                                    <summary style={{ cursor: 'pointer', color: '#1677ff' }}>
                                                        📚 引用了 {msg.meta.sources.length} 条运营规范（点击展开溯源）
                                                    </summary>
                                                    <div style={{ marginTop: 6, padding: '6px 10px', background: '#f8fafc', borderRadius: 6, display: 'flex', flexDirection: 'column', gap: 4 }}>
                                                        {msg.meta.sources.map((src, i) => (
                                                            <div key={i}>{i + 1}. {src}</div>
                                                        ))}
                                                    </div>
                                                </details>
                                            )}
                                        </div>
                                    )}
                                </div>
                                {isUser && (
                                    <Avatar style={{ backgroundColor: '#52c41a', flexShrink: 0 }}>
                                        我
                                    </Avatar>
                                )}
                            </div>
                        );
                    })}
                </div>

                {/* 快捷测试提问 */}
                <div style={{ marginBottom: 10, display: 'flex', flexWrap: 'wrap', gap: 8 }}>
                    {quickPrompts.map((p, i) => (
                        <Tag
                            key={i}
                            style={{ cursor: 'pointer', margin: 0 }}
                            onClick={() => !streaming && setInput(p)}
                        >
                            {p}
                        </Tag>
                    ))}
                </div>

                {/* 底部输入栏 */}
                <Space.Compact style={{ width: '100%' }}>
                    <Input
                        size="large"
                        value={input}
                        disabled={streaming}
                        placeholder="输入运营问题，按回车发送..."
                        onChange={(e) => setInput(e.target.value)}
                        onPressEnter={handleSend}
                    />
                    {streaming ? (
                        <Button size="large" danger type="primary" onClick={handleStop}>
                            停止生成
                        </Button>
                    ) : (
                        <Button
                            size="large"
                            type="primary"
                            disabled={!input.trim()}
                            onClick={handleSend}
                        >
                            发送
                        </Button>
                    )}
                </Space.Compact>
            </Card>
        </div>
    );
}
