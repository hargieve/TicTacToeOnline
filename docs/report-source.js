const fs = require('fs');
const path = require('path');
const {
  Document, Packer, Paragraph, TextRun, ImageRun, Table, TableRow, TableCell,
  WidthType, ShadingType, AlignmentType, HeadingLevel, LevelFormat, BorderStyle,
  PageBreak, Footer, PageNumber, TableOfContents,
} = require('docx');

const ROOT = '/home/claude/TicTacToeOnline';
const DIAG = ROOT + '/docs/diagrams';
const SHOT = ROOT + '/docs/screenshots';
const CONTENT_W = 9026; // A4 width minus 2 x 1in margins, in DXA
const FONT = 'Calibri';
const MONO = 'Consolas';

// ---------------------------------------------------------------- helpers
function runs(text, base = {}) {
  // **bold** and `code` inline markup
  const out = [];
  const re = /(\*\*[^*]+\*\*|`[^`]+`)/g;
  let last = 0, m;
  while ((m = re.exec(text)) !== null) {
    if (m.index > last) out.push(new TextRun({ text: text.slice(last, m.index), ...base }));
    const t = m[0];
    if (t.startsWith('**')) out.push(new TextRun({ text: t.slice(2, -2), bold: true, ...base }));
    else out.push(new TextRun({ text: t.slice(1, -1), font: MONO, size: 20, ...base }));
    last = m.index + t.length;
  }
  if (last < text.length) out.push(new TextRun({ text: text.slice(last), ...base }));
  return out;
}
const P = (text, opts = {}) => new Paragraph({ children: runs(text), spacing: { before: 100, after: 120, line: 276 }, alignment: opts.align, ...opts.p });
const HEADS = [];
const H1 = (t) => (HEADS.push([1, t]), new Paragraph({ heading: HeadingLevel.HEADING_1, children: [new TextRun(t)] }));
const H2 = (t) => (HEADS.push([2, t]), new Paragraph({ heading: HeadingLevel.HEADING_2, children: [new TextRun(t)] }));
const H3 = (t) => new Paragraph({ heading: HeadingLevel.HEADING_3, children: [new TextRun(t)] });
const B = (text, level = 0) => new Paragraph({ children: runs(text), numbering: { reference: 'bullets', level }, spacing: { after: 60, line: 264 } });
let listInst = 1;
const newList = () => { listInst++; return []; };
const N = (text) => new Paragraph({ children: runs(text), numbering: { reference: 'numbers', level: 0, instance: listInst }, spacing: { after: 60, line: 264 } });
const pageBreak = () => new Paragraph({ children: [new PageBreak()] });

let figNo = 0, tabNo = 0;
function caption(text, kind = 'Figure') {
  const n = kind === 'Figure' ? ++figNo : ++tabNo;
  return new Paragraph({
    alignment: AlignmentType.CENTER, keepLines: true, keepNext: kind === 'Table',
    spacing: kind === 'Table' ? { before: 160, after: 80 } : { before: 60, after: 200 },
    children: [new TextRun({ text: `${kind} ${n}. `, bold: true, italics: true, size: 19 }),
               new TextRun({ text, italics: true, size: 19 })],
  });
}

function pngSize(file) {
  const b = fs.readFileSync(file);
  return { w: b.readUInt32BE(16), h: b.readUInt32BE(20) };
}
function img(file, maxWIn = 6.2, maxHIn = 8.3) {
  const { w, h } = pngSize(file);
  let wpx = maxWIn * 96, hpx = wpx * h / w;
  if (hpx > maxHIn * 96) { hpx = maxHIn * 96; wpx = hpx * w / h; }
  return new Paragraph({
    alignment: AlignmentType.CENTER, keepNext: true, spacing: { before: 120, after: 40 },
    children: [new ImageRun({ type: 'png', data: fs.readFileSync(file), transformation: { width: Math.round(wpx), height: Math.round(hpx) },
      altText: { title: path.basename(file), description: path.basename(file), name: path.basename(file) } })],
  });
}

const border = { style: BorderStyle.SINGLE, size: 4, color: 'A0A0A0' };
const borders = { top: border, bottom: border, left: border, right: border };
function table(headers, rows, widthsPct, opts = {}) {
  const widths = widthsPct.map(p => Math.round(CONTENT_W * p / 100));
  widths[widths.length - 1] = CONTENT_W - widths.slice(0, -1).reduce((a, b) => a + b, 0);
  const size = opts.small ? 18 : 20;
  const mk = (text, i, header) => new TableCell({
    borders, width: { size: widths[i], type: WidthType.DXA },
    shading: header ? { fill: '1F4E79', type: ShadingType.CLEAR, color: 'auto' } : undefined,
    margins: { top: 50, bottom: 50, left: 90, right: 90 },
    children: String(text).split('\n').map(line => new Paragraph({
      spacing: { after: 0 },
      children: header ? [new TextRun({ text: line, bold: true, color: 'FFFFFF', size })]
                       : runs(line, { size }),
    })),
  });
  return new Table({
    width: { size: CONTENT_W, type: WidthType.DXA }, columnWidths: widths,
    rows: [
      new TableRow({ tableHeader: true, children: headers.map((h, i) => mk(h, i, true)) }),
      ...rows.map(r => new TableRow({ cantSplit: true, children: r.map((c, i) => mk(c, i, false)) })),
    ],
  });
}
function code(text) {
  const lines = text.replace(/\n$/, '').split('\n');
  return new Table({
    width: { size: CONTENT_W, type: WidthType.DXA }, columnWidths: [CONTENT_W],
    rows: [new TableRow({ children: [new TableCell({
      borders, width: { size: CONTENT_W, type: WidthType.DXA },
      shading: { fill: 'F3F3F3', type: ShadingType.CLEAR, color: 'auto' },
      margins: { top: 80, bottom: 80, left: 140, right: 140 },
      children: lines.map(l => new Paragraph({ spacing: { after: 0, line: 240 },
        children: [new TextRun({ text: l.length ? l : ' ', font: MONO, size: 17 })] })),
    })] })],
  });
}
const gap = () => new Paragraph({ spacing: { after: 80 }, children: [] });

// ---------------------------------------------------------------- data from the test run
const results = fs.readFileSync(ROOT + '/test-results.txt', 'utf8');
const loads = [...results.matchAll(/clients=(\d+) games=(\d+) moves=(\d+) total=(\d+) ms\s+move latency avg=([\d.]+) ms p95=([\d.]+) ms max=([\d.]+) ms errors=(\d+)/g)];
const detected = [...results.matchAll(/detected after (\d+) ms/g)].map(m => m[1]);
const summary = results.match(/Passed: (\d+)\s+Failed: (\d+)\s+Time: ([\d.]+) s/);
const passLines = [...results.matchAll(/^\s+(PASS|FAIL)\s+(.+?)\s{2,}\s*(\d+) ms$/gm)];
let section = '';
const testRows = [];
for (const line of results.split('\n')) {
  const s = line.match(/^== (.+) ==$/);
  if (s) { section = s[1]; continue; }
  const t = line.match(/^\s+(PASS|FAIL)\s+(.+?)\s{2,}\s*(\d+) ms$/);
  if (t) testRows.push([String(testRows.length + 1), section.replace(/ \(.*\)/, ''), t[2], t[1]]);
}
const serverLog = fs.readFileSync(ROOT + '/docs/server-log-example.txt', 'utf8');
const loc = { src: 0, test: 0 };
for (const [dir, key] of [['src', 'src'], ['test', 'test']]) {
  const walk = d => fs.readdirSync(d, { withFileTypes: true }).forEach(e => {
    const p = path.join(d, e.name);
    if (e.isDirectory()) walk(p); else if (p.endsWith('.java')) loc[key] += fs.readFileSync(p, 'utf8').split('\n').length;
  });
  walk(path.join(ROOT, dir));
}

// ---------------------------------------------------------------- content
const STUDENT = 'Muhammad Umar Rusjanto';
const NRP = '5025231176';
const REPO = 'https://github.com/Hargieve/TicTacToeOnline';

const TOC_PLACEHOLDER = {};
const cover = [
  new Paragraph({ spacing: { before: 1800 }, alignment: AlignmentType.CENTER, children: [new TextRun({ text: 'EF234302 Object-Oriented Programming (C, D, IUP)', size: 26, color: '555555' })] }),
  new Paragraph({ alignment: AlignmentType.CENTER, spacing: { after: 600 }, children: [new TextRun({ text: 'Final Exam: Team Project Report', size: 26, color: '555555' })] }),
  new Paragraph({ alignment: AlignmentType.CENTER, children: [new TextRun({ text: 'Tic-Tac-Toe Online', bold: true, size: 64, color: '1F4E79' })] }),
  new Paragraph({ alignment: AlignmentType.CENTER, spacing: { after: 1200 }, children: [new TextRun({ text: 'A GUI- and socket-based client-server game with chat', size: 30, color: '333333' })] }),
  new Paragraph({ alignment: AlignmentType.CENTER, children: [new TextRun({ text: STUDENT, bold: true, size: 28 })] }),
  new Paragraph({ alignment: AlignmentType.CENTER, children: [new TextRun({ text: `NRP ${NRP}`, size: 26 })] }),
  new Paragraph({ alignment: AlignmentType.CENTER, spacing: { after: 600 }, children: [new TextRun({ text: 'Team of one (individual submission)', size: 24, color: '555555' })] }),
  new Paragraph({ alignment: AlignmentType.CENTER, children: [new TextRun({ text: 'Lecturer: MM Irfan Subakti', size: 24 })] }),
  new Paragraph({ alignment: AlignmentType.CENTER, children: [new TextRun({ text: 'Institut Teknologi Sepuluh Nopember, December 2026', size: 24 })] }),
  new Paragraph({ alignment: AlignmentType.CENTER, spacing: { before: 400 }, children: [new TextRun({ text: `GitHub: ${REPO}`, size: 22, color: '1F4E79' })] }),
  pageBreak(),
  new Paragraph({ children: [new TextRun({ text: 'Contents', bold: true, size: 32, font: FONT, color: '1F4E79' })], spacing: { after: 200 } }),
  TOC_PLACEHOLDER,
  pageBreak(),
];

const body = [];
const add = (...xs) => body.push(...xs);

// 1 ---------------------------------------------------------------
add(H1('1. Introduction'),
  P('**Topic.** This project is a networked version of Tic-tac-toe with in-game chat. It follows the "Game + chat" example from the assignment. Players start a Swing desktop client, connect to a central server over TCP, and the server pairs them two by two. Each pair plays on a shared 3×3 board, can chat, sees a running score and can ask for rematches.'),
  P('Tic-tac-toe was chosen because its rules are small and well known. That leaves room to concentrate on what the exam is about: object-oriented design, a clearly specified communication protocol, multithreading, failure handling (server down or client down) and a proper test plan.'),
  P('**Main features**'),
  B('Multithreaded server with automatic matchmaking (lobby). Many games run at the same time.'),
  B('Swing client with a drawn game board, a chat panel, a status bar, a score line, and "Play again" / "Find new opponent" / "Reconnect" buttons.'),
  B('The server is authoritative: the server\'s copy of the board is the only real one, and every move is validated there.'),
  B('Detection of a server that is down and of a client that is down, using three mechanisms: a SHUTDOWN message, EOF/IOException, and a heartbeat timeout.'),
  B(`Automated test suite with ${summary[1]} tests (unit, stub, end-to-end, failure and load tests), plus a GUI system test driven by java.awt.Robot.`),
);

// 2 ---------------------------------------------------------------
add(H1('2. Team, Job Description and Distribution of Work'),
  P('The exam allows teams of up to three students. This project was done by **one student**, so every role below was carried out by the same person. The assignment says each member writes their own specification and job description, so the roles are still listed separately. That makes the division of the system into parts visible, and shows which part tests which.'),
  caption('Distribution of work', 'Table'),
  table(['Member', 'Share', 'Job description and contributions'], [
    [`${STUDENT}\n(NRP ${NRP})`, '100%',
      'Topic choice and requirements specification\n' +
      'Protocol design (message set, framing, heartbeat) and flowcharts\n' +
      'Server: TicTacToeServer, ClientHandler, Lobby, GameSession (multithreading, synchronisation, failure handling)\n' +
      'Shared model: Board, Mark, Message, Protocol\n' +
      'Client: ServerConnection, ServerListener, GameFrame, BoardPanel, ChatPanel, ConnectDialog\n' +
      'Test plan, stubs (StubClient, StubServer), unit, failure and load tests, GUI Robot test\n' +
      'Build scripts, README, GitHub repository, this report'],
  ], [24, 10, 66]),
  P('**Logical roles (as if in a team).** The system has two halves that use each other\'s functions: the **server side (A)** and the **client side (B)**. Following the "A designs the test case for B" rule, the work was split as follows:'),
  B('**Role A – Server developer.** Writes the server. Also writes `StubServer` and the client network tests, because the client (B) depends on the server\'s messages. A knows exactly what the server sends and in which situations.'),
  B('**Role B – Client developer.** Writes the GUI and `ServerConnection`. Also writes `StubClient` and the server tests, because the server (A) depends on what clients send. B knows which requests (including wrong ones) a client may produce.'),
  B('**Shared** – the protocol (`Protocol`, `Message`) and the game model (`Board`), which are agreed first so both halves can be built at the same time.'),
);

// 3 ---------------------------------------------------------------
add(H1('3. Specification'),
  H2('3.1 Functional requirements'),
  caption('Functional requirements', 'Table'),
  table(['ID', 'Requirement'], [
    ['F1', 'A player starts the client, enters server host, port and a name, and connects.'],
    ['F2', 'The server accepts many clients at the same time. Names are unique (duplicates get a number suffix, e.g. Ann2).'],
    ['F3', 'The server pairs waiting players. The first player of a pair plays X, the second plays O.'],
    ['F4', 'Players take turns clicking an empty cell. Only the player whose turn it is can move. Illegal moves are rejected with a reason.'],
    ['F5', 'The server detects a win (any of 8 lines) or a draw (full board) and informs both players. The winning line is highlighted.'],
    ['F6', 'Paired players can chat. Messages reach both players.'],
    ['F7', 'After a round, both players can agree to a rematch. The starting player alternates, and a score (wins / losses / draws) is kept per pairing.'],
    ['F8', 'If the opponent disconnects, the remaining player is told and can look for a new opponent.'],
    ['F9', 'If the server goes down (planned or crash), the client tells the user and offers Reconnect.'],
    ['F10', 'The server has console commands: list, stats, stop.'],
  ], [10, 90]),
  H2('3.2 Performance criteria and non-functional requirements'),
  caption('Performance criteria', 'Table'),
  table(['ID', 'Criterion', 'Target', 'Measured (Section 7)'], [
    ['P1', 'Move round-trip latency on a LAN/localhost', '< 50 ms', `avg ${loads[2][5]} ms, p95 ${loads[2][6]} ms at 400 clients`],
    ['P2', 'Concurrent clients without errors', '≥ 100', `${loads[2][1]} clients / ${loads[2][2]} games, ${loads[2][8]} errors`],
    ['P3', 'Detection of a crashed peer (socket closed)', '< 1 s', 'a few milliseconds'],
    ['P4', 'Detection of a frozen peer (no data)', '≤ 10 s', `${(detected[0] / 1000).toFixed(1)} s (client), ${(detected[1] / 1000).toFixed(1)} s (server)`],
    ['P5', 'GUI never freezes during network operations', 'always', 'connect runs in a SwingWorker; network callbacks use invokeLater'],
    ['P6', 'Portability / easy installation', 'JDK 17+, no libraries', 'plain javac + jar, scripts for Windows and Linux/macOS'],
  ], [7, 37, 18, 38]),
  H2('3.3 Interface specification'),
  P('The assignment asks for documented interfaces "in the generic sense". The project has three interfaces between its parts:'), ...newList(),
  N('**Network interface (client ↔ server):** the text protocol in Section 4.3. This is the contract between roles A and B.'),
  N('**Network layer ↔ GUI on the client:** the Java interface `ServerListener` (below). `ServerConnection` turns each server message into exactly one call. The GUI (`GameFrame`) and the test stand-in (`RecordingListener`) both implement it, which is polymorphism in practice.'),
  N('**Game model:** the class `Board` with `place`, `isLegal`, `winner`, `winningLine`, `isFull`. It has no networking and no GUI, so it can be unit-tested on its own.'),
  code(
`public interface ServerListener {
    void onWelcome(String name);                    // WELCOME
    void onWaiting();                               // WAITING
    void onGameStart(Mark myMark, String opponent); // START
    void onTurn(boolean myTurn);                    // YOUR_TURN / OPPONENT_TURN
    void onMoved(Mark mark, int cell);              // MOVED
    void onInvalid(String reason);                  // INVALID
    void onGameOver(String result, int[] line);     // GAME_OVER
    void onScore(int myWins, int oppWins, int draws);// SCORE
    void onChat(String from, String text);          // CHAT
    void onInfo(String text);                       // INFO
    void onOpponentLeft();                          // OPPONENT_LEFT
    void onError(String text);                      // ERROR
    void onDisconnected(String reason, boolean serverShutdown); // exactly once
}`),
  gap(),
  P('Calls arrive on the network thread. The contract states that GUI implementations must switch to the Swing event thread with `SwingUtilities.invokeLater`.'),
);

// 4 ---------------------------------------------------------------
add(H1('4. Design'),
  P('The design followed the order the assignment asks for: **specification → design → implementation**. The protocol and the `Board` model were fixed first, then the server and client were built against them.'),
  H2('4.1 Architecture'),
  img(DIAG + '/arch.png', 6.2, 4.2),
  caption('System architecture'),
  P('The code is split into three packages. `tictactoe.common` holds what both sides need: the protocol constants, the message parser/formatter and the game model. `tictactoe.server` holds the server and `tictactoe.client` holds the GUI client. Neither side depends on the other\'s package, so the server jar contains no GUI classes and the client jar contains no server classes.'),
  H2('4.2 Class design and OOP concepts'),
  img(DIAG + '/class_server.png', 6.2, 7.4),
  caption('Class diagram: common and server packages'),
  img(DIAG + '/class_client.png', 6.2, 5.0),
  caption('Class diagram: client package'),
  caption('Object-oriented concepts used', 'Table'),
  table(['OOP concept', 'Where it is used'], [
    ['Encapsulation', 'Board hides its Mark[] array, and moves can only be made through place(), which checks the rules. GameSession keeps turn, scores and rematch flags private, and players can only act through its methods.'],
    ['Inheritance', 'GameFrame extends JFrame, BoardPanel and ChatPanel extend JPanel, ConnectDialog extends JDialog. BoardPanel overrides paintComponent() to draw the board.'],
    ['Interfaces and polymorphism', 'ServerListener is implemented by GameFrame (real GUI) and RecordingListener (tests). ClientHandler implements Runnable. NamedThreadFactory implements ThreadFactory.'],
    ['Enumeration', 'Mark {X, O, EMPTY} with behaviour (opponent(), symbol()) instead of chars or ints.'],
    ['Composition / aggregation', 'GameSession has a Board and two ClientHandlers. GameFrame is composed of BoardPanel and ChatPanel. The server aggregates handlers and a Lobby.'],
    ['Immutability', 'Message objects cannot change after they are created, so they are safe to share between threads.'],
    ['Exceptions', 'IOException, SocketTimeoutException and ConnectException are caught and turned into clear user messages. Board throws IllegalArgumentException for illegal moves.'],
    ['Multithreading', 'Acceptor thread, thread pool of handlers, client reader thread, heartbeat ScheduledExecutorService, Swing EDT and SwingWorker. synchronized methods protect shared state.'],
    ['Single responsibility', 'Protocol only describes the protocol, Board only knows the rules, ServerConnection only talks to the network, and GameFrame only displays.'],
  ], [24, 76]),
);

add(H2('4.3 Communication protocol'),
  P('The protocol is plain text over TCP: **one message per line** (UTF-8, ending in `\\n`), written as `COMMAND arg1 arg2 ...`. Text makes the protocol easy to debug (you could even play with telnet). Line framing is simple with `BufferedReader.readLine()`. Chat text is the last argument and may contain spaces. Line breaks inside chat are replaced by spaces, so a chat message can never break the framing or inject a fake command.'),
  caption('Protocol messages', 'Table'),
  table(['Direction', 'Message', 'Meaning / when'], [
    ['C → S', 'HELLO <name>', 'Log in. Must be the first command; name is 1–16 of [A-Za-z0-9_-].'],
    ['C → S', 'MOVE <cell>', 'Place my mark in cell 0..8 (row by row).'],
    ['C → S', 'CHAT <text>', 'Send a chat line to my opponent (max. 200 characters).'],
    ['C → S', 'PLAY_AGAIN', 'After a round: ask for a rematch. Without an opponent: re-enter the lobby.'],
    ['C → S', 'QUIT', 'Leave politely; the server closes the connection.'],
    ['both', 'PING / PONG', 'Heartbeat. The client sends PING every 2 s and the answer is PONG.'],
    ['S → C', 'WELCOME <name>', 'Login accepted, with the final (unique) name.'],
    ['S → C', 'WAITING', 'In the lobby, waiting for an opponent.'],
    ['S → C', 'START <X|O> <opponent>', 'A round starts: clear the board; this is my mark.'],
    ['S → C', 'YOUR_TURN / OPPONENT_TURN', 'Whose move it is.'],
    ['S → C', 'MOVED <X|O> <cell>', 'A move was accepted (sent to both players).'],
    ['S → C', 'INVALID <reason>', 'Request rejected: not your turn, cell not available, game over, ...'],
    ['S → C', 'GAME_OVER <WIN|LOSE|DRAW> [a,b,c]', 'Round finished, with the winning line if there is one.'],
    ['S → C', 'SCORE <mine> <theirs> <draws>', 'Running score of this pairing.'],
    ['S → C', 'CHAT <from> <text>', 'A chat line (echoed to the sender too).'],
    ['S → C', 'INFO <text>', 'Notice, e.g. "Bob wants a rematch".'],
    ['S → C', 'OPPONENT_LEFT', 'The opponent quit, crashed or timed out.'],
    ['S → C', 'ERROR <text>', 'Protocol error (unknown command, bad name, no HELLO yet).'],
    ['S → C', 'SHUTDOWN', 'The server is stopping (planned). The connection closes next.'],
  ], [12, 33, 55], { small: true }),
  P('Figure 4 shows a complete session: login, matchmaking, moves, chat, the end of a round and a rematch. It works the same way as the Knock-Knock example in the book: each side only sends messages that are allowed in its current state.'),
  img(DIAG + '/seq_game.png', 6.2, 8.4),
  caption('Sequence diagram of a normal game'),
);

add(H2('4.4 Flowcharts'),
  P('**Server: one ClientHandler thread.** Every connected client has its own thread running the loop below. Every way the loop can end (EOF, timeout, I/O error, QUIT) goes through the same clean-up. This guarantees that the opponent is always told and that the player is always removed from the lobby.'),
  img(DIAG + '/flow_handler.png', 6.2, 4.6),
  caption('Flowchart of ClientHandler.run()'),
  P('**Server: move validation in GameSession.move().** The checks are done in a fixed order. Each failed check gives the player a specific reason.'),
  img(DIAG + '/flow_move.png', 3.6, 6.2),
  caption('Flowchart of move validation'),
  H2('4.5 Client state machine'),
  P('The client\'s behaviour can be described as a state machine. The GUI enables only the controls that make sense in the current state. For example, the board accepts clicks only in "MyTurn", chat is only possible with an opponent, and "Reconnect" is only possible when disconnected.'),
  img(DIAG + '/state_client.png', 6.2, 4.6),
  caption('Client state diagram'),
);

add(H2('4.6 Concurrency design'),
  caption('Threads', 'Table'),
  table(['Thread', 'Side', 'Job'], [
    ['acceptor', 'server', 'Waits in ServerSocket.accept() and hands each new socket to the pool.'],
    ['client-N (pool)', 'server', 'One ClientHandler per client: reads and dispatches that client\'s messages.'],
    ['shutdown-hook', 'server', 'On Ctrl+C / kill: sends SHUTDOWN to everyone, then closes the sockets.'],
    ['server-reader', 'client', 'Reads server lines and calls ServerListener.'],
    ['heartbeat', 'client', 'ScheduledExecutorService that sends PING every 2 s.'],
    ['Swing EDT / SwingWorker', 'client', 'All GUI updates happen on the EDT. The connect attempt runs in a SwingWorker so the window does not freeze.'],
  ], [24, 12, 64]),
  P('**Shared state and locking.** The two players of a game run on two different threads but share one GameSession. All its public methods are `synchronized`, so two moves can never interleave. For example, both players clicking at the same moment cannot both "win" the turn. The Lobby is also synchronized, so two players arriving at the same time cannot both be paired with the same waiting player. Each ClientHandler has its own `sendLock`, so lines written by different threads never mix. The lock order is always **session → handler send lock** and never the other way round, so a deadlock is not possible. The load test in Section 6 runs 200 games in parallel and checks this.'),
  H2('4.7 Failure handling design'),
  P('The assignment asks specifically for these cases: when the server is down the client should know, when a client is down the server should know, and connection errors must be handled with exceptions. Figure 8 shows the four main cases, and Table 7 lists every failure situation and the reaction to it.'),
  img(DIAG + '/seq_fail.png', 5.2, 6.0),
  caption('Detection of client-down and server-down'),
  caption('Failure cases', 'Table'),
  table(['Situation', 'How it is detected', 'Reaction'], [
    ['Client program closed or crashed', 'Server: readLine() returns null or throws IOException immediately.', 'Opponent receives OPPONENT_LEFT and can "Find new opponent". The player is removed from the lobby and the name is freed.'],
    ['Client frozen / network cable pulled', 'Server: read timeout of 8 s (setSoTimeout), even though a healthy client PINGs every 2 s → SocketTimeoutException.', 'Same as above.'],
    ['Server stopped by the operator', 'Client receives SHUTDOWN.', 'Dialog "Server shut down". Reconnect button enabled.'],
    ['Server crashed / killed', 'Client: EOF or IOException on read, or a write error.', 'Dialog "Connection lost … server may be down". Reconnect button.'],
    ['Server frozen / network lost', 'Client: no data (not even PONG) for 8 s → SocketTimeoutException.', 'Dialog "The server is not responding".'],
    ['Server not running when connecting', 'ConnectException in Socket.connect (5 s connect timeout).', 'Dialog "No server is running at host:port".'],
    ['Malformed or illegal input', 'Message.parse + validation in ClientHandler/GameSession.', 'ERROR or INVALID with a reason. The connection stays open.'],
    ['Unexpected bug in one handler', 'RuntimeException caught in ClientHandler.run().', 'Only that client is dropped. The server keeps running.'],
  ], [22, 39, 39], { small: true }),
);

// 5 ---------------------------------------------------------------
add(H1('5. Implementation'),
  H2('5.1 Project structure'),
  P(`The project is written in Java 17 with no external libraries (${loc.src} lines of application code and ${loc.test} lines of test code). It is built with plain javac and jar through build.sh / build.bat, which produce dist/server.jar and dist/client.jar.`),
  code(
`TicTacToeOnline/
├── src/tictactoe/common/   Protocol, Message, Board, Mark
├── src/tictactoe/server/   TicTacToeServer, ClientHandler, Lobby, GameSession,
│                           ServerLog, NamedThreadFactory
├── src/tictactoe/client/   ClientMain, GameFrame, BoardPanel, ChatPanel,
│                           ConnectDialog, ServerConnection, ServerListener
├── test/tictactoe/test/    AllTests, MiniTest, StubClient, StubServer, RecordingListener
├── test/tictactoe/client/  GuiDemo  (Robot-driven GUI test, makes the screenshots)
├── docs/                   diagrams (Mermaid + PNG), screenshots, example server log
├── build.sh / build.bat, run-server.*, run-client.*, run-tests.*
└── README.md`),
  gap(),
  H2('5.2 Key algorithms (pseudocode)'),
  P('**Matchmaking (Lobby.join, synchronized)**'),
  code(
`join(player):
    if waiting is empty OR waiting is player OR waiting is disconnected:
        waiting ← player;  return null            // player gets WAITING
    first ← waiting;  waiting ← empty
    return new GameSession(first as X, player as O)  // caller sends START`),
  gap(),
  P('**Win detection (Board.winningLine)**'),
  code(
`LINES = {0,1,2},{3,4,5},{6,7,8},{0,3,6},{1,4,7},{2,5,8},{0,4,8},{2,4,6}
for each line in LINES:
    if cells[line[0]] ≠ EMPTY and all three cells are equal: return line
return null                     // winner = EMPTY; draw if the board is full`),
  gap(),
  P('**Client heartbeat and server-down detection (ServerConnection)**'),
  code(
`connect(host, port, name):
    socket.connect(host:port, timeout 5 s)      // ConnectException → "No server running"
    socket.setSoTimeout(8 s)
    start reader thread; schedule every 2 s: send PING
    send HELLO name
reader thread:
    loop: line ← readLine()
          null                  → finish("server closed the connection")
          SocketTimeoutException → finish("server not responding")
          IOException            → finish("connection lost")
          SHUTDOWN               → finish("server was shut down")
          otherwise              → dispatch to ServerListener
finish(reason): only the first call counts (AtomicBoolean) → close socket,
                stop heartbeat, listener.onDisconnected(reason)`),
  gap(),
  P('**Clean-up when a client leaves (ClientHandler finally-block)**'),
  code(
`finally:
    session.playerLeft(this)   // opponent ← OPPONENT_LEFT, both leave the session
    server.removeClient(this)  // free the name, remove from the lobby
    socket.close()`),
  gap(),
  H2('5.3 Selected code'),
  P('The server-side move handler (GameSession.move) is the core of the game rules:'),
  code(
`synchronized void move(ClientHandler player, int cell) {
    if (closed)   { player.send(Message.of(INVALID, "Your opponent has left")); return; }
    if (roundOver){ player.send(Message.of(INVALID, "The game is over")); return; }
    if (player.getMark() != turn) { player.send(Message.of(INVALID, "Not your turn")); return; }
    if (!board.isLegal(cell))     { player.send(Message.of(INVALID, "Cell not available")); return; }

    board.place(cell, turn);
    broadcast(Message.of(MOVED, turn.symbol(), cell));
    Mark winner = board.winner();
    if (winner != Mark.EMPTY) { ... send GAME_OVER WIN / LOSE with the line, update score ... }
    else if (board.isFull())  { ... send GAME_OVER DRAW ... }
    else { turn = turn.opponent(); announceTurn(); }
}`),
  gap(),
  H2('5.4 User interface'),
  P('The screenshots below were taken automatically by the GUI system test (GuiDemo). It starts a server and real client windows, then plays with real mouse clicks and key presses through java.awt.Robot.'),
  img(SHOT + '/01_connect_dialog.png', 4.4, 3.6), caption('Connect dialog (host, port, name are validated before connecting)'),
  img(SHOT + '/04_game_over_win.png', 6.3, 3.0), caption('Two clients after a game: winning line highlighted, chat, score, Play again'),
  img(SHOT + '/03_game_in_progress.png', 6.3, 3.0), caption('Game in progress (Alice\'s board is locked while it is Bob\'s turn)'),
  img(SHOT + '/06_opponent_disconnected.png', 4.4, 3.2), caption('Client side when the opponent\'s program crashed'),
  img(SHOT + '/07_server_down.png', 4.4, 3.2), caption('Client side when the server crashed'),
  img(SHOT + '/08_cannot_connect.png', 4.4, 3.2), caption('Reconnect attempt while the server is still down'),
  P('**Server console.** The server writes a timestamped log that includes the thread name, which shows the multithreading at work. This excerpt is from a real run of server.jar. Bob\'s program was killed, and Carol froze, so she was dropped after the 8-second heartbeat timeout:'),
  code(serverLog.trim()),
  gap(),
);

// 6 ---------------------------------------------------------------
add(H1('6. Test Plan and Testing'),
  H2('6.1 Strategy'),
  P('Testing was planned together with the design, using the levels the assignment mentions:'),
  caption('Test levels', 'Table'),
  table(['Level', 'Tool / technique', 'What it proves'], [
    ['Unit tests', 'MiniTest (a small assert framework, so no JUnit download is needed)', 'Board rules (all 8 lines, draw, illegal moves), Message parsing/formatting, name and chat validation.'],
    ['Stub tests: server', 'StubClient – a fake client that can send any line (including wrong ones), crash or freeze', 'The server follows the protocol, rejects bad input, relays chat, handles rematch, and survives clients that crash or freeze. (Written by role B for A.)'],
    ['Stub tests: client', 'StubServer – a fake server that says exactly what the test wants, or crashes or goes silent', 'ServerConnection decodes every message, formats every request, sends heartbeats, and detects every server failure. (Written by role A for B.)'],
    ['End-to-end', 'Real server + two real ServerConnections with RecordingListener', 'Both halves work together for a full game, chat and an opponent leaving.'],
    ['Multithreaded / load', '20, 100 and 400 concurrent StubClients, each on its own thread', 'No race conditions, deadlocks or lost messages; latency stays low.'],
    ['Distributed', 'Server and clients as separate processes (and machines) over TCP', 'All automated tests use real TCP sockets between threads. Running server.jar and client.jar on different PCs on one LAN is part of the manual checklist (6.3).'],
    ['GUI system test', 'GuiDemo with java.awt.Robot (real clicks and typing)', 'GUI reacts correctly: turn locking, win display, rematch, opponent left, server down, cannot connect.'],
  ], [17, 35, 48], { small: true }),
  P('Run everything with `run-tests.sh` / `run-tests.bat`. The full suite takes about 20 seconds because two tests deliberately wait for the 8-second timeout.'),
  H2('6.2 Test cases and results'),
  P(`The complete automated suite gave **${summary[1]} passed, ${summary[2]} failed** (run time ${summary[3]} s). The GUI system test passed as well.`),
  caption('Automated test results', 'Table'),
  table(['#', 'Group', 'Test case', 'Result'], testRows, [5, 22, 63, 10], { small: true }),
  H2('6.3 Manual test checklist'),
  P('Some situations can only be checked by hand with separate programs or PCs. The table shows which ones are also covered by an automated test. Rows marked "manual" should be checked once on real machines before the demo.'),
  caption('Manual tests', 'Table'),
  table(['Scenario', 'Expected', 'Covered by'], [
    ['Start the client before the server', '"No server is running at localhost:5555"', 'automated (client test 1, GUI test)'],
    ['Type "stop" in the server console', 'Clients: "The server was shut down"', 'automated (graceful stop test)'],
    ['Kill the server process', 'Clients: "Connection lost … server may be down"', 'automated (server crash tests, GUI test)'],
    ['Start the server again, press Reconnect', 'Client logs in again and waits for an opponent', 'automated (reconnect test)'],
    ['Close one client window during a game', 'Other player: "Your opponent disconnected"', 'automated (client crash tests, GUI test)'],
    ['Same name twice', 'Second player becomes Name2', 'automated (duplicate names test)'],
    ['Chat with accents / emoji', 'Shown correctly (UTF-8)', 'automated (UTF-8 chat test)'],
    ['Two clients on two PCs (LAN IP), server on a third', 'Game starts, moves appear on both screens', 'manual'],
    ['Pull the network cable / turn Wi-Fi off on one client', 'Opponent informed after ~8 s; that client shows "not responding"', 'manual (simulated by the freeze tests)'],
  ], [36, 38, 26], { small: true }),
);

// 7 ---------------------------------------------------------------
add(H1('7. Analysis and Evaluation'),
  H2('7.1 Performance'),
  caption('Load test on localhost (2-core machine; latency = MOVE sent → MOVED received)', 'Table'),
  table(['Clients', 'Games', 'Moves', 'Total time', 'Avg latency', 'p95 latency', 'Max latency', 'Errors'],
    loads.map(m => [m[1], m[2], m[3], m[4] + ' ms', m[5] + ' ms', m[6] + ' ms', m[7] + ' ms', m[8]]),
    [11, 10, 10, 14, 14, 14, 15, 12], { small: true }),
  P(`All performance criteria from Section 3.2 are met. Even with ${loads[2][1]} simultaneous clients, the average move round trip stays below 1 ms on localhost and no message is lost. A human player clicks about once per second, so the server is far from its limit. A crashed peer is detected in milliseconds, because the operating system closes the socket. A frozen peer is detected after about ${(detected[0] / 1000).toFixed(0)} s, as designed.`),
  P('**Scalability.** The server uses one thread per client (from a cached pool). Each thread uses some memory (around 0.5–1 MB of stack), so this model works well for hundreds or a few thousand players. That is more than enough for this application. For tens of thousands of players, non-blocking I/O (java.nio Selector) or virtual threads (Java 21) would be the next step.'),
  H2('7.2 Strengths'),
  B('**Authoritative server:** a modified client cannot cheat. Every rule is checked on the server, and the client only displays what the server confirmed.'),
  B('**Clear separation:** the model, the network and the GUI are separate classes connected by small interfaces. The ServerListener interface made it possible to test the client network code without any window.'),
  B('**Robust failure handling:** every connection end goes through one clean-up path, so there are no "ghost" players in the lobby (there is a test for exactly this).'),
  B('**Testability:** stubs on both sides, plus a load test and a GUI robot test, catch problems in all layers.'),
  B('**Easy to install:** no libraries and no build tool. Scripts are provided for Windows and Linux/macOS.'),
  H2('7.3 Limitations and possible improvements'),
  caption('Limitations', 'Table'),
  table(['Limitation', 'Possible improvement'], [
    ['Traffic is unencrypted and there are no passwords; anyone can choose any free name.', 'Use SSLSocket (TLS) and add accounts with hashed passwords.'],
    ['If a connection drops, the running game is lost (no resume).', 'Keep the session for some seconds and let a reconnecting player with a token rejoin it.'],
    ['Matchmaking is first-come-first-served; you cannot choose an opponent.', 'Add a lobby list with invitations, or rooms with codes.'],
    ['Scores exist only during one pairing and are lost when the server stops.', 'Store results in a file or database and show a leaderboard.'],
    ['An 8-second timeout means a frozen peer is noticed after ~8 s.', 'A shorter interval detects faster but costs more traffic and causes false alarms on slow networks. 2 s / 8 s is a reasonable balance.'],
    ['One thread per client.', 'NIO selector or virtual threads for very large numbers of users.'],
    ['Only human vs human.', 'Add a computer opponent (minimax) for when nobody else is online.'],
  ], [50, 50], { small: true }),
);

// 8 ---------------------------------------------------------------
add(H1('8. Product Documentation'),
  H2('8.1 Installation'), ...newList(),
  N('Install a **JDK 17 or newer** (e.g. Eclipse Temurin). Check with `java -version` and `javac -version`.'),
  N(`Get the source: download the ZIP or run \`git clone ${REPO}\`.`),
  N('Build: run `build.bat` (Windows) or `./build.sh` (Linux/macOS). This creates `dist/server.jar` and `dist/client.jar`.'),
  N('Optional: run the tests with `run-tests.bat` or `./run-tests.sh`.'),
  H2('8.2 User guide'), ...newList(),
  N('On the server PC, start `run-server` (optionally with a port, e.g. `run-server 6000`). Leave the console open. It shows the log and accepts the commands list, stats and stop.'),
  N('On each player PC, start `run-client`. In the dialog enter the server host (`localhost` on the same PC, otherwise the server PC\'s IP address, found with `ipconfig` / `ip addr`), the port (default 5555) and your name, then click **Connect**.'),
  N('The first player sees "Waiting for an opponent...". When a second player connects, the game starts. The header shows who plays X and who plays O.'),
  N('When the status bar says **"Your turn"**, click an empty cell. Chat with the box on the right (press Enter to send).'),
  N('After a round, both players press **Play again** for a rematch. If your opponent leaves, press **Find new opponent**. If the server goes away, press **Reconnect...** once it is back.'),
  H2('8.3 Troubleshooting'),
  caption('Troubleshooting', 'Table'),
  table(['Problem', 'Cause and solution'], [
    ['"No server is running at host:port"', 'The server is not started, or the host or port is wrong. Start the server first and compare the port number.'],
    ['Server: "Could not start the server on port 5555"', 'The port is already used (maybe a second server is running). Stop it, or use another port for the server and the clients.'],
    ['It works on one PC, but a second PC cannot connect', 'Use the LAN IP instead of localhost. Allow Java / TCP 5555 in the Windows firewall of the server PC. Both PCs must be on the same network.'],
    ['"The server is not responding"', 'The server froze or the network dropped for more than 8 s. Restart the server and press Reconnect.'],
    ['"Your opponent disconnected"', 'The other player closed the program or lost the network. Press Find new opponent.'],
    ['Clicking the board does nothing', 'It is not your turn (see the status bar), or the round is over.'],
    ['Name not accepted', 'Use 1–16 letters, digits, _ or - with no spaces.'],
    ['"javac is not recognized"', 'Only a JRE is installed, or the JDK bin folder is not on PATH.'],
  ], [36, 64], { small: true }),
);

// 9 ---------------------------------------------------------------
add(H1('9. Conclusion'),
  P('The project delivers a working GUI- and socket-based client-server application: online Tic-tac-toe with chat, matchmaking, rematches and a score. The work followed specification → design → implementation. The protocol, the interfaces (ServerListener, Board) and the flowcharts were defined first and then implemented in three cleanly separated packages, using the main OOP concepts of the course: encapsulation, inheritance, interfaces and polymorphism, enums, composition, exceptions and multithreading.'),
  P(`The required failure cases are handled and tested. The client knows when the server is down (SHUTDOWN, EOF/exception, or heartbeat timeout), and the server knows when a client is down (EOF/exception or read timeout) and informs the opponent. A test plan with stubs on both sides, end-to-end tests, a multithreaded load test of up to ${loads[2][1]} clients and a robot-driven GUI test shows that the system is correct and fast (${summary[1]}/${summary[1]} automated tests pass, with sub-millisecond average move latency).`),
  P('The most important lesson was that networked programs fail in more ways than local ones. Treating "the other side disappeared" as a normal event, with one clean-up path and a heartbeat, made the application much more robust. Possible next steps are TLS and accounts, resuming a game after a short disconnect, and a computer opponent.'),
  H2('Source code'),
  P(`GitHub repository: ${REPO}`),
  P('The ZIP submission contains the full source code, the build and run scripts, the tests, the docs folder (diagrams and screenshots), this Report.pdf and Declaration.pdf.'),
  H2('References'),
  B('MM Irfan Subakti, Object-Oriented Programming (book), Section 15.11 The Team Project, profitina.com.'),
  B('Oracle, The Java Tutorials: All About Sockets (Knock Knock protocol example); Concurrency in Swing.'),
  B('Oracle, Java SE 17 API documentation: java.net.Socket, java.net.ServerSocket, java.util.concurrent.'),
);

// ---------------------------------------------------------------- static table of contents
function tocParas() {
  const pages = fs.existsSync('toc-pages.json') ? JSON.parse(fs.readFileSync('toc-pages.json', 'utf8')) : {};
  return HEADS.map(([lvl, t]) => new Paragraph({
    spacing: { after: lvl === 1 ? 60 : 20, before: lvl === 1 ? 100 : 0 },
    indent: { left: lvl === 1 ? 0 : 360 },
    tabStops: [{ type: 'right', position: CONTENT_W, leader: 'dot' }],
    children: [new TextRun({ text: t, bold: lvl === 1, size: lvl === 1 ? 22 : 21 }),
               new TextRun({ text: '\t' + (pages[t] || '0'), bold: lvl === 1, size: lvl === 1 ? 22 : 21 })],
  }));
}
fs.writeFileSync('headings.json', JSON.stringify(HEADS));

// ---------------------------------------------------------------- document
const doc = new Document({
  creator: STUDENT, title: 'Tic-Tac-Toe Online – Final Project Report',
  styles: {
    default: { document: { run: { font: FONT, size: 22 } } },
    paragraphStyles: [
      { id: 'Heading1', name: 'Heading 1', basedOn: 'Normal', next: 'Normal', quickFormat: true,
        run: { font: FONT, size: 32, bold: true, color: '1F4E79' },
        paragraph: { spacing: { before: 360, after: 160 }, keepNext: true, outlineLevel: 0 } },
      { id: 'Heading2', name: 'Heading 2', basedOn: 'Normal', next: 'Normal', quickFormat: true,
        run: { font: FONT, size: 26, bold: true, color: '2E75B6' },
        paragraph: { spacing: { before: 240, after: 120 }, keepNext: true, outlineLevel: 1 } },
      { id: 'Heading3', name: 'Heading 3', basedOn: 'Normal', next: 'Normal', quickFormat: true,
        run: { font: FONT, size: 23, bold: true },
        paragraph: { spacing: { before: 180, after: 80 }, keepNext: true, outlineLevel: 2 } },
    ],
  },
  numbering: { config: [
    { reference: 'bullets', levels: [
      { level: 0, format: LevelFormat.BULLET, text: '•', alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 540, hanging: 270 } } } },
      { level: 1, format: LevelFormat.BULLET, text: '–', alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 1080, hanging: 270 } } } } ] },
    { reference: 'numbers', levels: [
      { level: 0, format: LevelFormat.DECIMAL, text: '%1.', alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 540, hanging: 300 } } } } ] },
  ] },
  features: { updateFields: true },
  sections: [{
    properties: { page: { size: { width: 11906, height: 16838 }, margin: { top: 1440, bottom: 1440, left: 1440, right: 1440 } } },
    footers: { default: new Footer({ children: [new Paragraph({ alignment: AlignmentType.CENTER, children: [
      new TextRun({ text: `${STUDENT} (${NRP}) – EF234302 OOP Final – page `, size: 16, color: '777777' }),
      new TextRun({ children: [PageNumber.CURRENT], size: 16, color: '777777' }) ] })] }) },
    children: [...cover.flatMap(x => x === TOC_PLACEHOLDER ? tocParas() : [x]), ...body],
  }],
});

Packer.toBuffer(doc).then(buf => {
  fs.writeFileSync(process.argv[2] || 'Report.docx', buf);
  console.log('written', testRows.length, 'test rows,', loads.length, 'load rows, figs', figNo, 'tables', tabNo);
});
