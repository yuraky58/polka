// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;

/** A console, whoever gives it. */
interface Tty extends Closeable { void write(String s) throws IOException; void size(int cols, int rows) throws IOException; @Override void close(); }
