/**
 * <strong>Public API.</strong> The raw tool contract Buddy API schedules. A
 * tool implements {@link BuddyTool} (name / description / schema / {@code invoke})
 * and is registered in the {@link ToolRegistry}; {@link ToolCall} is the handle
 * passed to {@link BuddyTool#invoke} — the tool does whatever it likes (on any
 * thread, sending its own packets, calling out to anything) and calls
 * {@link ToolCall#complete} when the result is ready. Buddy API is a scheduler,
 * not an executor.
 *
 * <p>Also public: {@link Schema} (the JSON-schema builder every tool's
 * {@code parameterSchema} uses). The per-call {@code ToolContext} lives next door in
 * {@code agent.tool.api}; any server-side task execution ships in the tool pack
 * (Buddy) — not in Buddy API.
 */
package com.buddymc.buddy.api.agent.tool;
