import java.util.Scanner;

public class p2 {
    static int readInt(Scanner sc, int min, int max) {
        if (sc.hasNextInt()) {
            int value = sc.nextInt();
            if (value >= min && value <= max)
            return value;
        }
        System.out.println("Invalid input");
        System.exit(1);
        return 0;
    }

    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);

          System.out.print("Enter number of states (1-20): ");
        int states = readInt(sc, 1, 20);

        System.out.print("Enter number of input symbols (1-20): ");
        int symbols = readInt(sc, 1, 20);

        System.out.print("Enter the input symbols: ");
        char[] alphabet = new char[symbols];
        for (int i = 0; i < symbols; i++)
            alphabet[i] = sc.next().charAt(0);

        int[][] table = new int[states][symbols];
        System.out.println("Enter the transition table (states are 0 to " + (states - 1) + "):");
        for (int i = 0; i < states; i++) {
            for (int j = 0; j < symbols; j++) {
                System.out.print("  d(q" + i + ", " + alphabet[j] + ") = ");
                table[i][j] = readInt(sc, 0, states - 1);
            }
        }

        System.out.print("Enter the start state: ");
        int current = readInt(sc, 0, states - 1);

        System.out.print("Enter number of accepting states: ");
        int finals = readInt(sc, 0, states);

        boolean[] isFinal = new boolean[states];
        System.out.print("Enter the accepting states: ");
        for (int i = 0; i < finals; i++)
            isFinal[readInt(sc, 0, states - 1)] = true;

        System.out.print("Enter the input string: ");
        String str = sc.next();

        System.out.print("\nTransition path: q" + current);
        for (char c : str.toCharArray()) {
            int j = 0;
            while (j < symbols && alphabet[j] != c)
                j++;

            if (j == symbols) {
                System.out.println("\nInvalid symbol '" + c + "'. String is REJECTED");
                return;
            }

            current = table[current][j];
            System.out.print(" -(" + c + ")-> q" + current);
        }

        System.out.println(isFinal[current] ? "\nString is ACCEPTED" : "\nString is REJECTED");


    }
}
