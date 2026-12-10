package com.antcolonies.port;

import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** 1.20.1 stand-in for the newer game's StreamCodec: a decode and encode pair over a network buffer. */
public interface StreamCodec<B, V> {
    V decode(B buf);

    void encode(B buf, V value);

    static <B, V> StreamCodec<B, V> of(BiConsumer<B, V> encoder, Function<B, V> decoder) {
        return new StreamCodec<>() {
            @Override
            public V decode(B buf) {
                return decoder.apply(buf);
            }

            @Override
            public void encode(B buf, V value) {
                encoder.accept(buf, value);
            }
        };
    }

    /** Encoder as a member of the value ({@code value.write(buf)}). */
    static <B, V> StreamCodec<B, V> ofMember(BiConsumer<V, B> encoder, Function<B, V> decoder) {
        return of((buf, value) -> encoder.accept(value, buf), decoder);
    }

    static <B, V> StreamCodec<B, V> unit(V instance) {
        return of((buf, value) -> {
            if (value.getClass() != instance.getClass()) {
                throw new IllegalStateException("Can't encode '" + value + "', expected '" + instance + "'");
            }
        }, buf -> instance);
    }

    static <B, V> StreamCodec<B, V> recursive(Function<StreamCodec<B, V>, StreamCodec<B, V>> factory) {
        return new StreamCodec<>() {
            private StreamCodec<B, V> inner;

            private StreamCodec<B, V> inner() {
                if (inner == null) {
                    inner = factory.apply(this);
                }
                return inner;
            }

            @Override
            public V decode(B buf) {
                return inner().decode(buf);
            }

            @Override
            public void encode(B buf, V value) {
                inner().encode(buf, value);
            }
        };
    }

    default <O> StreamCodec<B, O> map(Function<? super V, ? extends O> to, Function<? super O, ? extends V> from) {
        StreamCodec<B, V> self = this;
        return of((buf, value) -> self.encode(buf, from.apply(value)), buf -> to.apply(self.decode(buf)));
    }

    default <O> StreamCodec<B, O> apply(CodecOperation<B, V, O> operation) {
        return operation.apply(this);
    }

    @SuppressWarnings("unchecked")
    default <S extends B> StreamCodec<S, V> cast() {
        return (StreamCodec<S, V>) this;
    }

    default <U> StreamCodec<B, U> dispatch(Function<? super U, ? extends V> type, Function<? super V, ? extends StreamCodec<? super B, ? extends U>> codec) {
        StreamCodec<B, V> self = this;
        return new StreamCodec<>() {
            @Override
            public U decode(B buf) {
                return codec.apply(self.decode(buf)).decode(buf);
            }

            @Override
            @SuppressWarnings("unchecked")
            public void encode(B buf, U value) {
                V key = type.apply(value);
                self.encode(buf, key);
                ((StreamCodec<B, U>) codec.apply(key)).encode(buf, value);
            }
        };
    }

    static <B, V> StreamCodec<B, V> lazy(Supplier<StreamCodec<B, V>> supplier) {
        return recursive(self -> supplier.get());
    }

    @FunctionalInterface
    interface CodecOperation<B, S, T> {
        StreamCodec<B, T> apply(StreamCodec<B, S> codec);
    }

    // --- Composite ---

    static <B, C, T1> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1, Function<T1, C> factory) {
        return of((buf, v) -> c1.encode(buf, g1.apply(v)), buf -> factory.apply(c1.decode(buf)));
    }

    static <B, C, T1, T2> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1,
                                                     StreamCodec<? super B, T2> c2, Function<C, T2> g2,
                                                     Function2<T1, T2, C> factory) {
        return of((buf, v) -> {
            c1.encode(buf, g1.apply(v));
            c2.encode(buf, g2.apply(v));
        }, buf -> factory.apply(c1.decode(buf), c2.decode(buf)));
    }

    static <B, C, T1, T2, T3> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1,
                                                         StreamCodec<? super B, T2> c2, Function<C, T2> g2,
                                                         StreamCodec<? super B, T3> c3, Function<C, T3> g3,
                                                         Function3<T1, T2, T3, C> factory) {
        return of((buf, v) -> {
            c1.encode(buf, g1.apply(v));
            c2.encode(buf, g2.apply(v));
            c3.encode(buf, g3.apply(v));
        }, buf -> {
            T1 t1 = c1.decode(buf);
            T2 t2 = c2.decode(buf);
            return factory.apply(t1, t2, c3.decode(buf));
        });
    }

    static <B, C, T1, T2, T3, T4> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1,
                                                             StreamCodec<? super B, T2> c2, Function<C, T2> g2,
                                                             StreamCodec<? super B, T3> c3, Function<C, T3> g3,
                                                             StreamCodec<? super B, T4> c4, Function<C, T4> g4,
                                                             Function4<T1, T2, T3, T4, C> factory) {
        return of((buf, v) -> {
            c1.encode(buf, g1.apply(v));
            c2.encode(buf, g2.apply(v));
            c3.encode(buf, g3.apply(v));
            c4.encode(buf, g4.apply(v));
        }, buf -> {
            T1 t1 = c1.decode(buf);
            T2 t2 = c2.decode(buf);
            T3 t3 = c3.decode(buf);
            return factory.apply(t1, t2, t3, c4.decode(buf));
        });
    }

    static <B, C, T1, T2, T3, T4, T5> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1,
                                                                 StreamCodec<? super B, T2> c2, Function<C, T2> g2,
                                                                 StreamCodec<? super B, T3> c3, Function<C, T3> g3,
                                                                 StreamCodec<? super B, T4> c4, Function<C, T4> g4,
                                                                 StreamCodec<? super B, T5> c5, Function<C, T5> g5,
                                                                 Function5<T1, T2, T3, T4, T5, C> factory) {
        return of((buf, v) -> {
            c1.encode(buf, g1.apply(v));
            c2.encode(buf, g2.apply(v));
            c3.encode(buf, g3.apply(v));
            c4.encode(buf, g4.apply(v));
            c5.encode(buf, g5.apply(v));
        }, buf -> {
            T1 t1 = c1.decode(buf);
            T2 t2 = c2.decode(buf);
            T3 t3 = c3.decode(buf);
            T4 t4 = c4.decode(buf);
            return factory.apply(t1, t2, t3, t4, c5.decode(buf));
        });
    }

    static <B, C, T1, T2, T3, T4, T5, T6> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1,
                                                                     StreamCodec<? super B, T2> c2, Function<C, T2> g2,
                                                                     StreamCodec<? super B, T3> c3, Function<C, T3> g3,
                                                                     StreamCodec<? super B, T4> c4, Function<C, T4> g4,
                                                                     StreamCodec<? super B, T5> c5, Function<C, T5> g5,
                                                                     StreamCodec<? super B, T6> c6, Function<C, T6> g6,
                                                                     Function6<T1, T2, T3, T4, T5, T6, C> factory) {
        return of((buf, v) -> {
            c1.encode(buf, g1.apply(v));
            c2.encode(buf, g2.apply(v));
            c3.encode(buf, g3.apply(v));
            c4.encode(buf, g4.apply(v));
            c5.encode(buf, g5.apply(v));
            c6.encode(buf, g6.apply(v));
        }, buf -> {
            T1 t1 = c1.decode(buf);
            T2 t2 = c2.decode(buf);
            T3 t3 = c3.decode(buf);
            T4 t4 = c4.decode(buf);
            T5 t5 = c5.decode(buf);
            return factory.apply(t1, t2, t3, t4, t5, c6.decode(buf));
        });
    }

    static <B, C, T1, T2, T3, T4, T5, T6, T7> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1,
                                                                         StreamCodec<? super B, T2> c2, Function<C, T2> g2,
                                                                         StreamCodec<? super B, T3> c3, Function<C, T3> g3,
                                                                         StreamCodec<? super B, T4> c4, Function<C, T4> g4,
                                                                         StreamCodec<? super B, T5> c5, Function<C, T5> g5,
                                                                         StreamCodec<? super B, T6> c6, Function<C, T6> g6,
                                                                         StreamCodec<? super B, T7> c7, Function<C, T7> g7,
                                                                         Function7<T1, T2, T3, T4, T5, T6, T7, C> factory) {
        return of((buf, v) -> {
            c1.encode(buf, g1.apply(v));
            c2.encode(buf, g2.apply(v));
            c3.encode(buf, g3.apply(v));
            c4.encode(buf, g4.apply(v));
            c5.encode(buf, g5.apply(v));
            c6.encode(buf, g6.apply(v));
            c7.encode(buf, g7.apply(v));
        }, buf -> {
            T1 t1 = c1.decode(buf);
            T2 t2 = c2.decode(buf);
            T3 t3 = c3.decode(buf);
            T4 t4 = c4.decode(buf);
            T5 t5 = c5.decode(buf);
            T6 t6 = c6.decode(buf);
            return factory.apply(t1, t2, t3, t4, t5, t6, c7.decode(buf));
        });
    }

    static <B, C, T1, T2, T3, T4, T5, T6, T7, T8> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1,
                                                                             StreamCodec<? super B, T2> c2, Function<C, T2> g2,
                                                                             StreamCodec<? super B, T3> c3, Function<C, T3> g3,
                                                                             StreamCodec<? super B, T4> c4, Function<C, T4> g4,
                                                                             StreamCodec<? super B, T5> c5, Function<C, T5> g5,
                                                                             StreamCodec<? super B, T6> c6, Function<C, T6> g6,
                                                                             StreamCodec<? super B, T7> c7, Function<C, T7> g7,
                                                                             StreamCodec<? super B, T8> c8, Function<C, T8> g8,
                                                                             Function8<T1, T2, T3, T4, T5, T6, T7, T8, C> factory) {
        return of((buf, v) -> {
            c1.encode(buf, g1.apply(v));
            c2.encode(buf, g2.apply(v));
            c3.encode(buf, g3.apply(v));
            c4.encode(buf, g4.apply(v));
            c5.encode(buf, g5.apply(v));
            c6.encode(buf, g6.apply(v));
            c7.encode(buf, g7.apply(v));
            c8.encode(buf, g8.apply(v));
        }, buf -> {
            T1 t1 = c1.decode(buf);
            T2 t2 = c2.decode(buf);
            T3 t3 = c3.decode(buf);
            T4 t4 = c4.decode(buf);
            T5 t5 = c5.decode(buf);
            T6 t6 = c6.decode(buf);
            T7 t7 = c7.decode(buf);
            return factory.apply(t1, t2, t3, t4, t5, t6, t7, c8.decode(buf));
        });
    }

    // --- Factories with more arguments than java.util.function has ---

    @FunctionalInterface
    interface Function2<A, B, R> {
        R apply(A a, B b);
    }

    @FunctionalInterface
    interface Function3<A, B, C, R> {
        R apply(A a, B b, C c);
    }

    @FunctionalInterface
    interface Function4<A, B, C, D, R> {
        R apply(A a, B b, C c, D d);
    }

    @FunctionalInterface
    interface Function5<A, B, C, D, E, R> {
        R apply(A a, B b, C c, D d, E e);
    }

    @FunctionalInterface
    interface Function6<A, B, C, D, E, F, R> {
        R apply(A a, B b, C c, D d, E e, F f);
    }

    @FunctionalInterface
    interface Function7<A, B, C, D, E, F, G, R> {
        R apply(A a, B b, C c, D d, E e, F f, G g);
    }

    @FunctionalInterface
    interface Function8<A, B, C, D, E, F, G, H, R> {
        R apply(A a, B b, C c, D d, E e, F f, G g, H h);
    }
}
