package com.astragram.core.util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Shunting-yard expression evaluator.
 *
 * <p>Operators: {@code + - * / % ^}, parentheses, unary minus/plus, functions
 * {@code sqrt/abs/min/max/round} plus a few conveniences, constants {@code pi} and {@code e}.
 * Errors are reported as clear {@link IllegalArgumentException} messages.</p>
 */
public final class ExpressionEvaluator {

    private static final int NUM = 0;
    private static final int OP = 1;
    private static final int FUNCTION = 2;
    private static final int LPAREN = 3;
    private static final int RPAREN = 4;
    private static final int COMMA = 5;
    private static final int UNARY = 6;

    private static final Map<String, Integer> ARITY = new HashMap<>();

    static {
        for (String name : new String[]{"sqrt", "abs", "round", "floor", "ceil", "sin", "cos", "tan",
                "log", "log10", "exp"}) {
            ARITY.put(name, 1);
        }
        ARITY.put("min", -1);
        ARITY.put("max", -1);
        ARITY.put("pow", 2);
    }

    private static final Map<String, Double> CONSTANTS = new HashMap<>();

    static {
        CONSTANTS.put("pi", Math.PI);
        CONSTANTS.put("\u03c0", Math.PI);
        CONSTANTS.put("e", Math.E);
        CONSTANTS.put("tau", Math.PI * 2.0);
    }

    private ExpressionEvaluator() {
    }

    /** Evaluates an expression or throws {@link IllegalArgumentException} with a readable reason. */
    public static double eval(String expr) {
        if (expr == null || expr.trim().isEmpty()) {
            throw new IllegalArgumentException("\u041f\u0443\u0441\u0442\u043e\u0435 \u0432\u044b\u0440\u0430\u0436\u0435\u043d\u0438\u0435");
        }
        List<Token> tokens = tokenize(expr);
        List<Token> rpn = toRpn(tokens);
        return evaluateRpn(rpn);
    }

    /** Returns {@code null} when the expression is valid, otherwise a human-readable error. */
    public static String error(String expr) {
        try {
            eval(expr);
            return null;
        } catch (RuntimeException e) {
            String message = e.getMessage();
            return message == null || message.isEmpty() ? e.getClass().getSimpleName() : message;
        }
    }

    private static List<Token> tokenize(String expr) {
        List<Token> tokens = new ArrayList<>();
        int i = 0;
        int length = expr.length();
        while (i < length) {
            char c = expr.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            if (Character.isDigit(c) || (c == '.' && i + 1 < length && Character.isDigit(expr.charAt(i + 1)))) {
                int start = i;
                boolean dot = false;
                while (i < length) {
                    char d = expr.charAt(i);
                    if (Character.isDigit(d)) {
                        i++;
                    } else if (d == '.' && !dot) {
                        dot = true;
                        i++;
                    } else {
                        break;
                    }
                }
                if (i < length && (expr.charAt(i) == 'e' || expr.charAt(i) == 'E')) {
                    int save = i;
                    i++;
                    if (i < length && (expr.charAt(i) == '+' || expr.charAt(i) == '-')) {
                        i++;
                    }
                    int digitsStart = i;
                    while (i < length && Character.isDigit(expr.charAt(i))) {
                        i++;
                    }
                    if (i == digitsStart) {
                        i = save;
                    }
                }
                String text = expr.substring(start, i);
                try {
                    double value = Double.parseDouble(text);
                    if (Double.isInfinite(value) || Double.isNaN(value)) {
                        throw new IllegalArgumentException("\u0421\u043b\u0438\u0448\u043a\u043e\u043c \u0431\u043e\u043b\u044c\u0448\u043e\u0435 \u0447\u0438\u0441\u043b\u043e: " + text);
                    }
                    tokens.add(new Token(NUM, text, value));
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("\u041d\u0435\u043a\u043e\u0440\u0440\u0435\u043a\u0442\u043d\u043e\u0435 \u0447\u0438\u0441\u043b\u043e: " + text);
                }
                continue;
            }
            if (Character.isLetter(c) || c == '_') {
                int start = i;
                while (i < length && (Character.isLetterOrDigit(expr.charAt(i)) || expr.charAt(i) == '_')) {
                    i++;
                }
                String raw = expr.substring(start, i);
                String name = raw.toLowerCase(Locale.ROOT);
                int lookahead = i;
                while (lookahead < length && Character.isWhitespace(expr.charAt(lookahead))) {
                    lookahead++;
                }
                boolean call = lookahead < length && expr.charAt(lookahead) == '(';
                if (call) {
                    if (!ARITY.containsKey(name)) {
                        throw new IllegalArgumentException("\u041d\u0435\u0438\u0437\u0432\u0435\u0441\u0442\u043d\u0430\u044f \u0444\u0443\u043d\u043a\u0446\u0438\u044f: " + raw);
                    }
                    tokens.add(new Token(FUNCTION, name, 0.0));
                } else {
                    if (CONSTANTS.containsKey(name)) {
                        tokens.add(new Token(NUM, raw, CONSTANTS.get(name)));
                    } else {
                        throw new IllegalArgumentException("\u041d\u0435\u0438\u0437\u0432\u0435\u0441\u0442\u043d\u0430\u044f \u043f\u0435\u0440\u0435\u043c\u0435\u043d\u043d\u0430\u044f: " + raw);
                    }
                }
                continue;
            }
            switch (c) {
                case '+':
                case '-':
                case '*':
                case '/':
                case '%':
                case '^':
                    tokens.add(new Token(OP, String.valueOf(c), 0.0));
                    i++;
                    break;
                case '(':
                    tokens.add(new Token(LPAREN, "(", 0.0));
                    i++;
                    break;
                case ')':
                    tokens.add(new Token(RPAREN, ")", 0.0));
                    i++;
                    break;
                case ',':
                    tokens.add(new Token(COMMA, ",", 0.0));
                    i++;
                    break;
                default:
                    throw new IllegalArgumentException("\u041d\u0435\u0438\u0437\u0432\u0435\u0441\u0442\u043d\u044b\u0439 \u0441\u0438\u043c\u0432\u043e\u043b: '"
                            + c + "' (\u043f\u043e\u0437\u0438\u0446\u0438\u044f " + i + ")");
            }
        }
        if (tokens.isEmpty()) {
            throw new IllegalArgumentException("\u041f\u0443\u0441\u0442\u043e\u0435 \u0432\u044b\u0440\u0430\u0436\u0435\u043d\u0438\u0435");
        }
        return tokens;
    }

    private static List<Token> toRpn(List<Token> tokens) {
        List<Token> output = new ArrayList<>();
        Deque<Token> operators = new ArrayDeque<>();
        Deque<ParenInfo> parens = new ArrayDeque<>();
        Token previous = null;

        for (Token token : tokens) {
            if (previous != null && previous.type == FUNCTION && token.type != LPAREN) {
                throw new IllegalArgumentException("\u041e\u0436\u0438\u0434\u0430\u043b\u0430\u0441\u044c '(' \u043f\u043e\u0441\u043b\u0435 \u0444\u0443\u043d\u043a\u0446\u0438\u0438 "
                        + previous.text);
            }
            switch (token.type) {
                case NUM:
                    output.add(token);
                    break;
                case FUNCTION:
                    operators.push(token);
                    break;
                case COMMA:
                    if (parens.isEmpty() || !parens.peek().function) {
                        throw new IllegalArgumentException("\u0417\u0430\u043f\u044f\u0442\u0430\u044f \u0432\u043d\u0435 \u0444\u0443\u043d\u043a\u0446\u0438\u0438");
                    }
                    while (!operators.isEmpty() && operators.peek().type != LPAREN) {
                        output.add(operators.pop());
                    }
                    parens.peek().args++;
                    break;
                case RPAREN:
                    if (parens.isEmpty()) {
                        throw new IllegalArgumentException("\u041b\u0438\u0448\u043d\u044f\u044f \u0437\u0430\u043a\u0440\u044b\u0432\u0430\u044e\u0449\u0430\u044f \u0441\u043a\u043e\u0431\u043a\u0430");
                    }
                    ParenInfo info = parens.pop();
                    while (!operators.isEmpty() && operators.peek().type != LPAREN) {
                        output.add(operators.pop());
                    }
                    if (operators.isEmpty()) {
                        throw new IllegalArgumentException("\u041d\u0435\u0437\u0430\u043a\u0440\u044b\u0442\u0430\u044f \u0441\u043a\u043e\u0431\u043a\u0430");
                    }
                    operators.pop();
                    if (info.function) {
                        if (!operators.isEmpty() && operators.peek() == info.functionToken) {
                            operators.pop();
                        }
                        int args = info.args;
                        if (previous != null && previous.type == LPAREN) {
                            args = 0;
                        }
                        info.functionToken.arity = args;
                        output.add(info.functionToken);
                    }
                    break;
                case LPAREN:
                    parens.push(new ParenInfo(previous != null && previous.type == FUNCTION,
                            previous != null && previous.type == FUNCTION ? previous : null));
                    operators.push(token);
                    break;
                case OP:
                case UNARY:
                    if (isUnaryContext(previous)) {
                        if ("-".equals(token.text)) {
                            operators.push(new Token(UNARY, "-", 0.0));
                        } else if ("+".equals(token.text)) {
                            operators.push(new Token(UNARY, "+", 0.0));
                        } else {
                            throw new IllegalArgumentException("\u041d\u0435\u043a\u043e\u0440\u0440\u0435\u043a\u0442\u043d\u044b\u0439 \u043e\u043f\u0435\u0440\u0430\u0442\u043e\u0440: " + token.text);
                        }
                    } else {
                        while (!operators.isEmpty() && shouldPop(operators.peek(), token)) {
                            output.add(operators.pop());
                        }
                        operators.push(token);
                    }
                    break;
                default:
                    throw new IllegalArgumentException("\u041d\u0435\u043a\u043e\u0440\u0440\u0435\u043a\u0442\u043d\u043e\u0435 \u0432\u044b\u0440\u0430\u0436\u0435\u043d\u0438\u0435");
            }
            previous = token;
        }
        if (previous != null && previous.type == FUNCTION) {
            throw new IllegalArgumentException("\u041e\u0436\u0438\u0434\u0430\u043b\u0430\u0441\u044c '(' \u043f\u043e\u0441\u043b\u0435 \u0444\u0443\u043d\u043a\u0446\u0438\u0438 "
                    + previous.text);
        }
        if (!parens.isEmpty()) {
            throw new IllegalArgumentException("\u041d\u0435\u0437\u0430\u043a\u0440\u044b\u0442\u0430\u044f \u0441\u043a\u043e\u0431\u043a\u0430");
        }
        while (!operators.isEmpty()) {
            Token token = operators.pop();
            if (token.type == LPAREN) {
                throw new IllegalArgumentException("\u041d\u0435\u0437\u0430\u043a\u0440\u044b\u0442\u0430\u044f \u0441\u043a\u043e\u0431\u043a\u0430");
            }
            output.add(token);
        }
        return output;
    }

    private static boolean isUnaryContext(Token previous) {
        if (previous == null) {
            return true;
        }
        return previous.type == OP || previous.type == UNARY || previous.type == LPAREN
                || previous.type == COMMA || previous.type == FUNCTION;
    }

    private static boolean shouldPop(Token top, Token current) {
        if (top.type == LPAREN || top.type == FUNCTION) {
            return false;
        }
        if (top.type == UNARY) {
            return 3 > precedence(current);
        }
        int topPrecedence = precedence(top);
        int currentPrecedence = precedence(current);
        if ("^".equals(top.text)) {
            return topPrecedence > currentPrecedence;
        }
        return topPrecedence >= currentPrecedence;
    }

    private static int precedence(Token token) {
        if (token.type == UNARY) {
            return 3;
        }
        if (token.type != OP && token.type != UNARY) {
            return 0;
        }
        String op = token.text;
        if ("+".equals(op) || "-".equals(op)) {
            return 1;
        }
        if ("*".equals(op) || "/".equals(op) || "%".equals(op)) {
            return 2;
        }
        if ("^".equals(op)) {
            return 4;
        }
        return 0;
    }

    private static double evaluateRpn(List<Token> rpn) {
        Deque<Double> stack = new ArrayDeque<>();
        for (Token token : rpn) {
            if (token.type == NUM) {
                stack.push(token.value);
            } else if (token.type == UNARY) {
                requireStack(stack, 1, "\u0443\u043d\u0430\u0440\u043d\u043e\u0433\u043e \u043e\u043f\u0435\u0440\u0430\u0442\u043e\u0440\u0430");
                double value = stack.pop();
                stack.push("-".equals(token.text) ? -value : value);
            } else if (token.type == OP) {
                requireStack(stack, 2, "\u043e\u043f\u0435\u0440\u0430\u0442\u043e\u0440\u0430 " + token.text);
                double right = stack.pop();
                double left = stack.pop();
                stack.push(applyOperator(token.text, left, right));
            } else if (token.type == FUNCTION) {
                int arity = token.arity;
                if (arity < 0) {
                    arity = 1;
                }
                if (stack.size() < arity) {
                    throw new IllegalArgumentException("\u041d\u0435\u0434\u043e\u0441\u0442\u0430\u0442\u043e\u0447\u043d\u043e \u0430\u0440\u0433\u0443\u043c\u0435\u043d\u0442\u043e\u0432 \u0443 \u0444\u0443\u043d\u043a\u0446\u0438\u0438 "
                            + token.text);
                }
                double[] args = new double[arity];
                for (int i = arity - 1; i >= 0; i--) {
                    args[i] = stack.pop();
                }
                stack.push(applyFunction(token.text, args));
            } else {
                throw new IllegalArgumentException("\u041d\u0435\u043a\u043e\u0440\u0440\u0435\u043a\u0442\u043d\u043e\u0435 \u0432\u044b\u0440\u0430\u0436\u0435\u043d\u0438\u0435");
            }
        }
        if (stack.size() != 1) {
            throw new IllegalArgumentException("\u041d\u0435\u043a\u043e\u0440\u0440\u0435\u043a\u0442\u043d\u043e\u0435 \u0432\u044b\u0440\u0430\u0436\u0435\u043d\u0438\u0435");
        }
        double result = stack.pop();
        if (Double.isNaN(result)) {
            throw new IllegalArgumentException("\u0420\u0435\u0437\u0443\u043b\u044c\u0442\u0430\u0442 \u043d\u0435 \u044f\u0432\u043b\u044f\u0435\u0442\u0441\u044f \u0447\u0438\u0441\u043b\u043e\u043c");
        }
        return result;
    }

    private static void requireStack(Deque<Double> stack, int count, String what) {
        if (stack.size() < count) {
            throw new IllegalArgumentException("\u041d\u0435\u0434\u043e\u0441\u0442\u0430\u0442\u043e\u0447\u043d\u043e \u043e\u043f\u0435\u0440\u0430\u043d\u0434\u043e\u0432 \u0434\u043b\u044f " + what);
        }
    }

    private static double applyOperator(String op, double left, double right) {
        if ("+".equals(op)) {
            return left + right;
        }
        if ("-".equals(op)) {
            return left - right;
        }
        if ("*".equals(op)) {
            return left * right;
        }
        if ("/".equals(op)) {
            if (right == 0.0) {
                throw new IllegalArgumentException("\u0414\u0435\u043b\u0435\u043d\u0438\u0435 \u043d\u0430 \u043d\u043e\u043b\u044c");
            }
            return left / right;
        }
        if ("%".equals(op)) {
            if (right == 0.0) {
                throw new IllegalArgumentException("\u0414\u0435\u043b\u0435\u043d\u0438\u0435 \u043d\u0430 \u043d\u043e\u043b\u044c");
            }
            return left % right;
        }
        if ("^".equals(op)) {
            return Math.pow(left, right);
        }
        throw new IllegalArgumentException("\u041d\u0435\u0438\u0437\u0432\u0435\u0441\u0442\u043d\u044b\u0439 \u043e\u043f\u0435\u0440\u0430\u0442\u043e\u0440: " + op);
    }

    private static double applyFunction(String name, double[] args) {
        int expected = ARITY.containsKey(name) ? ARITY.get(name) : 1;
        if (expected >= 0 && args.length != expected) {
            throw new IllegalArgumentException("\u0424\u0443\u043d\u043a\u0446\u0438\u044f " + name + " \u043e\u0436\u0438\u0434\u0430\u0435\u0442 "
                    + expected + " \u0430\u0440\u0433\u0443\u043c\u0435\u043d\u0442(\u043e\u0432), \u043f\u043e\u043b\u0443\u0447\u0435\u043d\u043e " + args.length);
        }
        if (args.length == 0) {
            throw new IllegalArgumentException("\u0424\u0443\u043d\u043a\u0446\u0438\u044f " + name + " \u0442\u0440\u0435\u0431\u0443\u0435\u0442 \u0430\u0440\u0433\u0443\u043c\u0435\u043d\u0442\u044b");
        }
        if ("sqrt".equals(name)) {
            if (args[0] < 0.0) {
                throw new IllegalArgumentException("sqrt \u0438\u0437 \u043e\u0442\u0440\u0438\u0446\u0430\u0442\u0435\u043b\u044c\u043d\u043e\u0433\u043e \u0447\u0438\u0441\u043b\u0430");
            }
            return Math.sqrt(args[0]);
        }
        if ("abs".equals(name)) {
            return Math.abs(args[0]);
        }
        if ("round".equals(name)) {
            return Math.round(args[0]);
        }
        if ("floor".equals(name)) {
            return Math.floor(args[0]);
        }
        if ("ceil".equals(name)) {
            return Math.ceil(args[0]);
        }
        if ("sin".equals(name)) {
            return Math.sin(args[0]);
        }
        if ("cos".equals(name)) {
            return Math.cos(args[0]);
        }
        if ("tan".equals(name)) {
            return Math.tan(args[0]);
        }
        if ("exp".equals(name)) {
            return Math.exp(args[0]);
        }
        if ("log".equals(name)) {
            if (args[0] <= 0.0) {
                throw new IllegalArgumentException("\u041b\u043e\u0433\u0430\u0440\u0438\u0444\u043c \u043d\u0435 \u043e\u043f\u0440\u0435\u0434\u0435\u043b\u0451\u043d");
            }
            return Math.log(args[0]);
        }
        if ("log10".equals(name)) {
            if (args[0] <= 0.0) {
                throw new IllegalArgumentException("\u041b\u043e\u0433\u0430\u0440\u0438\u0444\u043c \u043d\u0435 \u043e\u043f\u0440\u0435\u0434\u0435\u043b\u0451\u043d");
            }
            return Math.log10(args[0]);
        }
        if ("min".equals(name)) {
            double result = args[0];
            for (int i = 1; i < args.length; i++) {
                result = Math.min(result, args[i]);
            }
            return result;
        }
        if ("max".equals(name)) {
            double result = args[0];
            for (int i = 1; i < args.length; i++) {
                result = Math.max(result, args[i]);
            }
            return result;
        }
        if ("pow".equals(name)) {
            return Math.pow(args[0], args[1]);
        }
        throw new IllegalArgumentException("\u041d\u0435\u0438\u0437\u0432\u0435\u0441\u0442\u043d\u0430\u044f \u0444\u0443\u043d\u043a\u0446\u0438\u044f: " + name);
    }

    private static final class Token {
        final int type;
        final String text;
        final double value;
        int arity;

        Token(int type, String text, double value) {
            this.type = type;
            this.text = text;
            this.value = value;
        }
    }

    private static final class ParenInfo {
        final boolean function;
        final Token functionToken;
        int args = 1;

        ParenInfo(boolean function, Token functionToken) {
            this.function = function;
            this.functionToken = functionToken;
        }
    }
}
