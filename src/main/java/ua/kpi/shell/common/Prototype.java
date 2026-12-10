package ua.kpi.shell.common;

/** Об'єкт, що вміє створювати власну глибоку копію. */
public interface Prototype<T> {
    T clone();
}
