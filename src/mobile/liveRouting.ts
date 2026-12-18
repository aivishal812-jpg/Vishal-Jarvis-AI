/**
 * Camera-vs-screen visual routing for Gemini Live.
 *
 * Two different "eyes" exist and must never be confused:
 *  - Live camera: video frames streamed to the model (realtimeInput.video).
 *  - Phone screen: read_screen / screen_action(inspect) via accessibility.
 *
 * When the camera is ON, visual questions ("এটা কী জিনিস", "what do you
 * see") are about the camera feed. The model must answer from the frames
 * and must never reach for the accessibility screen reader. This module
 * enforces that in three layers: setup instruction, tool declarations
 * (screen-read actions removed while camera intent is on), and a hard
 * tool-call guard that redirects instead of executing.
 */

type Args = Record<string, unknown> | null | undefined;

/** True when a tool call would read the phone screen via accessibility. */
export function isScreenReadToolCall(name: string, args: Args): boolean {
  if (name !== 'mobile_action' || !args || typeof args !== 'object') return false;
  const action = String((args as Args)?.action || '');
  if (action === 'read_screen') {
    // read_screen with an explicit URL reads a webpage, not the phone
    // screen; that stays allowed in camera mode.
    const url = String((args as Args)?.url || '').trim();
    return url.length === 0;
  }
  if (action === 'screen_action') {
    const operation = String((args as Args)?.operation || 'inspect');
    return operation === 'inspect';
  }
  return false;
}

/**
 * Hard guard: while the camera is on, a screen-read tool call is never
 * executed. Returns the tool response to send back to the model instead,
 * or null when the call may proceed.
 */
export function screenReadGuard(
  cameraOn: boolean,
  name: string,
  args: Args,
): Record<string, unknown> | null {
  if (!cameraOn || !isScreenReadToolCall(name, args)) return null;
  return {
    status: 'camera_mode',
    message:
      'Live camera is ON and video frames are being sent to you. Do not read the phone screen and do not mention accessibility. ' +
      'Answer the user from what you can see in the latest camera video frames. If the frames are unclear, say what you can make out and ask the user to move the camera closer or hold it steady.',
  };
}

/** Setup system-instruction block that separates camera from screen. */
export function visualRoutingInstruction(cameraOn: boolean): string {
  const base =
    '\nCRITICAL VISUAL ROUTING — CAMERA vs PHONE SCREEN: ' +
    'There are two different visual sources and you must never confuse them. ' +
    '(1) LIVE CAMERA: when the user turns the live camera on, you receive real video frames of the world around the phone. ' +
    'Questions like "এটা কী জিনিস", "ভিডিওতে কী দেখা যাচ্ছে", "what is this", "what do you see" are about that camera feed: answer directly from the latest video frames, describe what is actually visible, and NEVER call read_screen or screen_action and NEVER mention accessibility in camera mode. ' +
    '(2) PHONE SCREEN: only when the camera is OFF and the user explicitly asks about the phone screen itself (e.g. "screen পড়ো", "আমার screen-এ কী আছে", "what is on my screen") may you call action=\'read_screen\'. ' +
    'A vague visual question while the camera is on is always a camera question, never a screen question.';
  return cameraOn
    ? base + '\nThe live camera is ON right now for this session: visual questions must be answered from the video frames only.'
    : base + '\nThe live camera is currently OFF.';
}

/** Mid-session context note sent when the camera toggles. */
export function cameraContextNote(cameraOn: boolean): string {
  return cameraOn
    ? '[System note: The user just turned the LIVE CAMERA ON. You are now receiving video frames from the phone camera. ' +
      'For any visual question ("এটা কী", "what is this", "what do you see", "ভিডিওতে কী দেখা যাচ্ছে") answer ONLY from the camera video frames. ' +
      'Do not call read_screen or screen_action, do not try to read the phone screen, and do not mention accessibility.]'
    : '[System note: The user just turned the live camera OFF. You are no longer receiving video frames. ' +
      'If the user now explicitly asks what is on their phone screen, you may use action=\'read_screen\' as before.]';
}

interface ToolDecl {
  name: string;
  description?: string;
  parameters?: {
    properties?: Record<string, { enum?: string[] } & Record<string, unknown>>;
  } & Record<string, unknown>;
}

/**
 * Tool declarations for a Live setup. While camera intent is on, the
 * screen-read actions are removed from the mobile_action enum entirely,
 * so the model cannot even express that call for this session/reconnect.
 */
export function liveToolsForCamera<T extends ToolDecl>(cameraOn: boolean, tools: readonly T[]): T[] {
  if (!cameraOn) return [...tools];
  return tools.map(tool => {
    if (tool.name !== 'mobile_action') return tool;
    const actionProp = tool.parameters?.properties?.action;
    if (!actionProp?.enum) return tool;
    return {
      ...tool,
      description:
        (tool.description || '') +
        ' NOTE: Live camera is ON: read_screen and screen_action are unavailable in this session; answer visual questions from the camera video frames.',
      parameters: {
        ...tool.parameters,
        properties: {
          ...tool.parameters?.properties,
          action: {
            ...actionProp,
            enum: actionProp.enum.filter(a => a !== 'read_screen' && a !== 'screen_action'),
          },
        },
      },
    } as T;
  });
}
