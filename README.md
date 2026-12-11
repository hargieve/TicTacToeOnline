# Tic-Tac-Toe Online

A networked Tic-tac-toe game with in-game chat, written in Java (Swing GUI + TCP sockets).
Final project for **EF234302 Object-Oriented Programming** (ITS), by
**Muhammad Umar Rusjanto (5025231176)**.

- Multithreaded server: any number of players. The lobby pairs them two by two, and each pair plays its own game.
- Swing client: a clickable board, a chat panel, a running score, rematches and "find new opponent".
- The server holds the only real copy of the board, so a client cannot cheat by sending illegal moves.
- Failure handling: if the server goes down, the client notices. If a client goes down, the server and the opponent notice. This works through EOF/exception detection plus a heartbeat (PING every 2 s, timeout 8 s).
- 45 automated tests: unit tests, stub client/server tests, end-to-end tests, failure tests and a load test with 400 concurrent clients. There is also a GUI system test driven by `java.awt.Robot`.

## Requirements

- JDK 17 or newer (`java -version` and `javac -version` must work).
- No other libraries are needed. The project builds with plain `javac` and `jar`.

## Build

```
./build.sh          (Linux / macOS)
build.bat           (Windows)
```

This produces `dist/server.jar` and `dist/client.jar`.

## Run

1. Start the server (default port 5555):
   ```
   ./run-server.sh            or   run-server.bat
   ./run-server.sh 6000       (other port)
   ```
   Server console commands: `list` (players), `stats` (counters), `stop` (graceful shutdown).

2. Start two clients (on the same PC or on different PCs in the same network):
   ```
   ./run-client.sh            or   run-client.bat
   ```
   Enter the server host (`localhost`, or the server PC's IP address such as `192.168.1.10`), the port, and a name.
   You can also connect directly: `./run-client.sh localhost 5555 Alice`.

3. The first player waits. When the second player connects, the game starts. X always moves first in round 1, and the starting player alternates in later rounds.

## Test

```
./run-tests.sh          full suite (about 20 s, includes 8-second timeout tests)
./run-tests.sh quick    skips the slow timeout and large load tests
run-tests.bat
```

GUI system test (needs a display; it opens windows and moves the mouse):
```
java -cp out:out-test tictactoe.client.GuiDemo screenshots      (Windows: out;out-test)
```

## Protocol (summary)

The protocol is line-based UTF-8 text with one message per line: `COMMAND arg1 arg2 ...`

| Client → Server | Server → Client |
|---|---|
| `HELLO <name>` | `WELCOME <name>`, `WAITING`, `START <X/O> <opponent>` |
| `MOVE <0-8>` | `YOUR_TURN`, `OPPONENT_TURN`, `MOVED <X/O> <cell>`, `INVALID <reason>` |
| `CHAT <text>` | `CHAT <from> <text>` |
| `PLAY_AGAIN` | `GAME_OVER <WIN/LOSE/DRAW> [a,b,c]`, `SCORE <me> <opp> <draws>`, `INFO <text>` |
| `PING` / `PONG` | `PING` / `PONG`, `OPPONENT_LEFT`, `ERROR <text>`, `SHUTDOWN` |
| `QUIT` | |

Cells are numbered 0–8, row by row. Full details are in `Report.pdf`, `Declaration.pdf` and in `src/tictactoe/common/Protocol.java`.

## Troubleshooting

| Problem | Fix |
|---|---|
| "No server is running at host:port" | Start the server first, and check that the host and port match. |
| Server: "Could not start the server on port 5555" | Another program (or a second server) already uses the port. Run `run-server 6000` and connect clients to 6000. |
| Clients on another PC cannot connect | Use the server PC's LAN IP address instead of `localhost`, and allow Java / port 5555 in that PC's firewall. |
| "The server is not responding" after a few seconds | The server froze or the network dropped. Restart the server and press **Reconnect**. |
| "Opponent disconnected" | Your opponent closed the game or lost the connection. Press **Find new opponent**. |
| `javac` not found | Install a JDK (not only a JRE) and add its `bin` folder to `PATH`. |
| Name rejected | Names must be 1–16 characters long and use only letters, digits, `_` or `-`, with no spaces. |

## Project layout

```
src/tictactoe/common   Protocol, Message, Board, Mark      (shared)
src/tictactoe/server   TicTacToeServer, ClientHandler, Lobby, GameSession, ...
src/tictactoe/client   ClientMain, GameFrame, BoardPanel, ChatPanel, ConnectDialog,
                       ServerConnection, ServerListener
test/tictactoe/test    AllTests, MiniTest, StubClient, StubServer, RecordingListener
test/tictactoe/client  GuiDemo (Robot-driven GUI test + screenshots)
docs/                  diagrams (Mermaid sources + PNG), screenshots
```
