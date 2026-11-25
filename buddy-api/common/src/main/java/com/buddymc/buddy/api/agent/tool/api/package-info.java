/**
 * <strong>Public API.</strong> {@link ToolContext} — the per-call context (the
 * tool-call id plus a deadline helper) a server-side tool uses when building a
 * task record.
 *
 * <p>The reflective {@code @BuddyAction} / {@code @Arg} authoring layer that
 * used to live here has been removed: a tool is just a
 * {@link com.buddymc.buddy.api.agent.tool.BuddyTool} (name, description, schema,
 * {@code invoke}). Buddy provides optional authoring sugar (a {@code Schema}
 * builder and a {@code TaskDispatch} helpers) for packs that want them.
 */
package com.buddymc.buddy.api.agent.tool.api;
