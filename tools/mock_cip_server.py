#!/usr/bin/env python3
"""Minimal EtherNet/IP / CIP TCP server used to exercise the Android app's client.

It understands RegisterSession, UnregisterSession and unconnected SendRRData
containing a CIP Read Tag request. Tag A1 is a DINT array, R1 is a REAL array.
"""
import os
import socket
import struct
import sys
import threading

HOST = "127.0.0.1"
PORT = int(os.environ.get("MOCK_CIP_PORT", "44818"))
SESSION = 0x12345678


def u16(b, off):
    return struct.unpack_from("<H", b, off)[0]


def u32(b, off):
    return struct.unpack_from("<I", b, off)[0]


def parse_tag_path(path):
    i = 0
    name = ""
    index = 0
    while i < len(path):
        seg = path[i]
        if seg == 0x91:
            length = path[i + 1]
            name = path[i + 2:i + 2 + length].decode("utf-8")
            i += 2 + length
            if length & 1:
                i += 1
        elif seg == 0x28:
            index = path[i + 1]
            i += 2
        elif seg == 0x29:
            index = struct.unpack_from("<H", path, i + 2)[0]
            i += 4
        elif seg == 0x2A:
            index = struct.unpack_from("<I", path, i + 2)[0]
            i += 6
        else:
            raise ValueError("unknown path segment 0x%02X" % seg)
    return name, index


STORE = {}
STORE_LOCK = threading.Lock()
LIMITS = {"A": 504, "C": 1600, "D": 1600}
for n in range(1, 9):
    LIMITS["A%d" % n] = 504
    LIMITS["B%d" % n] = 500


def default_value(tag, index):
    if tag == "C":
        base = 1000.0
    elif tag == "D":
        base = 2000.0
    elif tag.startswith("B"):
        base = 500.0
    elif tag == "A":
        base = 10000.0
    else:
        base = 0.0
    return base + index * 0.25 + 1.0


def read_tag_response(cip):
    service = cip[0]
    path_words = cip[1]
    path = cip[2:2 + path_words * 2]
    count = u16(cip, 2 + path_words * 2)
    name, index = parse_tag_path(path)
    print("READ", name, index, count, flush=True)

    if name not in LIMITS or index + count > LIMITS[name]:
        return bytes([service | 0x80, 0, 0x05, 0])

    with STORE_LOCK:
        values = []
        for i in range(count):
            key = (name, index + i)
            if key not in STORE:
                STORE[key] = default_value(name, index + i)
            values.append(STORE[key])
    data = b"".join(struct.pack("<f", v) for v in values)
    return bytes([service | 0x80, 0, 0, 0]) + struct.pack("<H", 0x00CA) + data


def write_tag_response(cip):
    service = cip[0]
    path_words = cip[1]
    path = cip[2:2 + path_words * 2]
    off = 2 + path_words * 2
    type_code = u16(cip, off)
    count = u16(cip, off + 2)
    data = cip[off + 4:]
    name, index = parse_tag_path(path)
    print("WRITE", name, index, count, "type=0x%04X" % type_code, flush=True)

    if name not in LIMITS or index + count > LIMITS[name]:
        return bytes([service | 0x80, 0, 0x05, 0])
    if type_code != 0x00CA or len(data) < count * 4:
        return bytes([service | 0x80, 0, 0x03, 0])
    with STORE_LOCK:
        for i in range(count):
            STORE[(name, index + i)] = struct.unpack_from("<f", data, i * 4)[0]
    return bytes([service | 0x80, 0, 0, 0])

def cpf_item(payload, wanted):
    item_count = u16(payload, 6)
    off = 8
    for _ in range(item_count):
        item_type = u16(payload, off)
        item_len = u16(payload, off + 2)
        off += 4
        data = payload[off:off + item_len]
        if item_type == wanted:
            return data
        off += item_len
        if item_len & 1:
            off += 1
    return None


def unconnected_body(cip_reply):
    body = struct.pack("<IHH", 0, 0, 2)
    body += struct.pack("<HH", 0, 0)
    body += struct.pack("<HH", 0x00B2, len(cip_reply))
    body += cip_reply
    if len(cip_reply) & 1:
        body += b"\x00"
    return body


def forward_open_response(cip):
    service = cip[0] | 0x80
    # O->T CID, T->O CID, serial, vendor, originator serial, API, API, app reply
    body = struct.pack("<IIHHI", 0x0000BEEF, 0x0000CAFE, 1, 0x1234, 1)
    body += struct.pack("<II", 500, 500)
    body += b"\x00\x00"
    return bytes([service, 0, 0, 0]) + body


def handle(conn):
    try:
        while True:
            header = recv_exact(conn, 24)
            if header is None:
                return
            command, length, session = struct.unpack_from("<HHI", header, 0)
            context = header[12:20]
            payload = recv_exact(conn, length) if length else b""
            if payload is None:
                return
            if command == 0x0065:
                reply_payload = struct.pack("<I", 1)
                reply_session = SESSION
            elif command == 0x0066:
                reply_payload = b""
                reply_session = session
            elif command == 0x006F:
                cip = cpf_item(payload, 0x00B2)
                if cip is None:
                    return
                if cip[0] in (0x54, 0x5B):
                    cip_reply = forward_open_response(cip)
                elif cip[0] == 0x4C:
                    cip_reply = read_tag_response(cip)
                elif cip[0] == 0x4D:
                    cip_reply = write_tag_response(cip)
                else:
                    cip_reply = bytes([cip[0] | 0x80, 0, 0x08, 0])
                reply_payload = unconnected_body(cip_reply)
                reply_session = session
            elif command == 0x0070:
                data = cpf_item(payload, 0x00B1)
                if data is None or len(data) < 2:
                    return
                seq = data[:2]
                if data[2] == 0x4D:
                    cip_reply = write_tag_response(data[2:])
                else:
                    cip_reply = read_tag_response(data[2:])
                body = struct.pack("<IHH", 0, 0, 2)
                body += struct.pack("<HHI", 0x00A1, 4, 0x0000CAFE)
                body += struct.pack("<HH", 0x00B1, 2 + len(cip_reply))
                body += seq + cip_reply
                if (2 + len(cip_reply)) & 1:
                    body += b"\x00"
                reply_payload = body
                reply_session = session
            else:
                return

            reply = struct.pack("<HHII", command, len(reply_payload),
                                 reply_session, 0) + context + struct.pack("<I", 0)
            conn.sendall(reply + reply_payload)
    except (ConnectionError, OSError) as e:
        print("connection closed:", e, flush=True)
    finally:
        conn.close()


def recv_exact(conn, n):
    buf = b""
    while len(buf) < n:
        chunk = conn.recv(n - len(buf))
        if not chunk:
            return None
        buf += chunk
    return buf


def main():
    s = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    s.bind((HOST, PORT))
    s.listen(5)
    print("mock CIP server on %s:%d" % (HOST, PORT), flush=True)
    while True:
        conn, _ = s.accept()
        threading.Thread(target=handle, args=(conn,), daemon=True).start()


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        sys.exit(0)
