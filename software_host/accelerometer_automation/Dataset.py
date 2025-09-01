import numpy as np
import pandas as pd
import sys
from sklearn.preprocessing import LabelEncoder
from scipy.stats import skew, kurtosis
from scipy.signal import welch, hilbert
import librosa
import h5py
import tqdm

def extract_features(signal_3c, sampling_rate=100.0):
    """
    Extracts features from a 3-channel seismic signal.
    
    Parameters:
        signal_3c: np.ndarray of shape (3, 400)
        sampling_rate: float, e.g., 100 Hz
    
    Returns:
        feature_dict: dict of extracted features
    """
    features = []
    
    for i in range(3):
        x = signal_3c[i]

        # Time-domain features
        features.append(np.sqrt(np.mean(x ** 2)))
        features.append(np.max(np.abs(x)))
        features.append(((x[:-1] * x[1:]) < 0).sum())
        features.append(skew(x))
        features.append(kurtosis(x))
        features.append(np.sum(np.square(x / np.linalg.norm(x) + 1e-12) * np.log2(np.square(x / np.linalg.norm(x) + 1e-12))))

        # Frequency-domain features
        freqs, psd = welch(x, fs=sampling_rate)
        psd_norm = psd / np.sum(psd + 1e-12)
        spec_centroid = np.sum(freqs * psd_norm)
        features.append(spec_centroid)
        features.append(np.sqrt(np.sum(((freqs - spec_centroid) ** 2) * psd_norm)))
        features.append(-np.sum(psd_norm * np.log2(psd_norm + 1e-12)))
        features.append(freqs[np.argmax(psd)])

        # Wavelet features (MFCCs for general representation)
        mfccs = librosa.feature.mfcc(y=x.astype(float), sr=sampling_rate, n_mfcc=5)
        for j in range(mfccs.shape[0]):
            features.append(np.mean(mfccs[j]))

    # Polarization features (3-component)
    # Covariance matrix
    cov = np.cov(signal_3c)
    eigvals, _ = np.linalg.eigh(cov)
    eigvals = np.sort(eigvals)[::-1]
    # Rectilinearity: ratio of largest to sum of all
    features.append(eigvals[0] / np.sum(eigvals + 1e-12))
    features.append((eigvals[0] - eigvals[1]) / (eigvals[0] + eigvals[1] + eigvals[2] + 1e-12))
    
    # Hilbert-based features
    analytic = hilbert(signal_3c, axis=1)
    envelope = np.abs(analytic)
    inst_freq = np.diff(np.unwrap(np.angle(analytic)), axis=1) * sampling_rate / (2 * np.pi)
    for i in range(3):
        features.append(np.mean(envelope[i]))
        features.append(np.mean(inst_freq[i]))
    return features

def convert_into_features():
    with h5py.File("scsn_ps_2000_2017_shuf.hdf5", 'r') as f:
        X = f['X'][:]
        Y = f['Y'][:]
    rows = []
    for i in tqdm(range(X.shape[0])):
        row = extract_features(X[i,:,:])
        row.append(Y[i])
        rows.append(row)

    pd.DataFrame(rows).to_csv("scsn_ps_advanced_extraced.csv")

def import_earthquake(split_pctgs, dataset_index=0):
    
    if dataset_index==0:
        dataset = pd.read_csv("data/scsn_ps_advanced_extracted.csv")
        dataset = dataset.drop(columns=["Unnamed: 0"])
    elif dataset_index==1:
        dataset = pd.read_csv("data/scsn_ps_extracted.csv")
        dataset = dataset.drop(columns=["Unnamed: 0"])
        dataset["spEnergy_0"] = dataset["spEnergy_0"].apply(lambda x: complex(x).real)
        dataset["spEnergy_1"] = dataset["spEnergy_1"].apply(lambda x: complex(x).real)
        dataset["spEnergy_2"] = dataset["spEnergy_2"].apply(lambda x: complex(x).real)
    else:
        d1 = pd.read_csv("data/scsn_ps_advanced_extracted.csv")
        d1 = d1.drop(columns=["Unnamed: 0", "53"])
        d2 = pd.read_csv("data/scsn_ps_extracted.csv")
        d2 = d2.drop(columns=["Unnamed: 0"])
        d2["spEnergy_0"] = d2["spEnergy_0"].apply(lambda x: complex(x).real)
        d2["spEnergy_1"] = d2["spEnergy_1"].apply(lambda x: complex(x).real)
        d2["spEnergy_2"] = d2["spEnergy_2"].apply(lambda x: complex(x).real)
        dataset = pd.concat([d1,d2], axis=1)

    dataset = dataset.to_numpy()     
    np.random.seed(0) #for reproducibility
    np.random.shuffle(dataset)
    n_samples = dataset.shape[0]

    cum_pctg = 0
    X_sets = []
    Y_sets = []
    for pctg in split_pctgs:
        start_index = int(cum_pctg*n_samples)
        cum_pctg += pctg
        end_index = int(cum_pctg*n_samples)
        x_set = dataset[start_index:end_index,:-1]
        X_sets.append(x_set)
        Y_sets.append(dataset[start_index:end_index,-1])

    return X_sets, Y_sets

def calculate_params(matrix): 
    params = []
    for i in range(matrix.shape[1] - 1):
        mean = np.mean(matrix[:,i])
        std = np.std(matrix[:,i])
        perc25 = np.percentile(matrix[:,i],25)
        perc50 = np.percentile(matrix[:,i],50)
        perc75 = np.percentile(matrix[:,i],75)
        f = np.fft.fft(matrix[:,i])
        spEnergy = np.sum(f**2)/len(f)
        params.append(mean)
        params.append(std)
        params.append(perc25)
        params.append(perc50)
        params.append(perc75)
        params.append(spEnergy)
    params.append(matrix[0,3])
    return params

def import_accelerometer(split_pctgs):
    dataframes = []
    for i in range(15):
        string = "accelerometer/" + str(i+1) + ".csv"
        dataframes.append(pd.read_csv(string,header=None))
        dataframes[i].columns = ["pos","x","y","z","action"]

    for i,dataframe in enumerate(dataframes):
        dataframes[i] = dataframe.drop("pos",axis=1)

    
    dataset = np.zeros((1,19))
    for dataframe in dataframes:
        matrix = dataframe.to_numpy()
        matrices = []
        matrices.append(matrix[matrix[:,3]==1])
        matrices.append(matrix[matrix[:,3]==2])
        matrices.append(matrix[matrix[:,3]==3])
        matrices.append(matrix[matrix[:,3]==4])
        matrices.append(matrix[matrix[:,3]==5])
        matrices.append(matrix[matrix[:,3]==6])
        matrices.append(matrix[matrix[:,3]==7])
        for i,matrix in enumerate(matrices):
            if i != 1:
                stop = False
                index = 0
                while(not stop):
                    if index + 1000 > matrix.shape[0]:
                        sample = matrix[index:matrix.shape[0]]
                        if sample.shape[0] != 0:
                            features = calculate_params(sample)
                        stop = True
                    else:
                        sample = matrix[index:index + 1000]
                        features = calculate_params(sample)
                    index += 1000
                    dataset = np.insert(dataset,dataset.shape[0],features,axis=0)
            else:
                sample = matrix
                features = calculate_params(sample)
                dataset = np.insert(dataset,dataset.shape[0],features,axis=0)

    dataset = np.delete(dataset,0,0)
    np.random.seed(0) #for reproducibility
    np.random.shuffle(dataset)
    n_samples = dataset.shape[0]

    cum_pctg = 0
    X_sets = []
    Y_sets = []
    for pctg in split_pctgs:
        start_index = int(cum_pctg*n_samples)
        cum_pctg += pctg
        end_index = int(cum_pctg*n_samples)
        x_set = dataset[start_index:end_index,:18]
        X_sets.append(x_set)
        Y_sets.append(dataset[start_index:end_index,18]-1)

    return X_sets, Y_sets



def import_vehicles(split_pctgs):
    csvs = ['xaa','xab','xac','xad','xae','xaf','xag','xah','xai']
    dfs = []
    for csv in csvs:
        dfs.append(pd.read_csv('datasets/vehicles/' + csv + '.csv',sep=' '))

    dataframe = pd.concat([dfs[0],dfs[1],dfs[2],dfs[3],dfs[4],dfs[5],dfs[6],dfs[7],dfs[8]])
    dataset = dataframe.to_numpy()
    for i in range(dataset.shape[0]):
        if dataset[i,18] == 'saab':
            dataset[i,18] = 0
        elif dataset[i,18] == 'van':
            dataset[i,18] = 1
        elif dataset[i,18] == 'opel':
            dataset[i,18] = 2
        elif dataset[i,18] == 'bus':
            dataset[i,18] = 3
        else:
            print("The name of a class is wrong")
            sys.exit()
    
    np.random.seed(0) #for reproducibility
    np.random.shuffle(dataset)
    n_samples = dataset.shape[0]

    cum_pctg = 0
    X_sets = []
    Y_sets = []
    for pctg in split_pctgs:
        start_index = int(cum_pctg*n_samples)
        cum_pctg += pctg
        end_index = int(cum_pctg*n_samples)
        x_set = dataset[start_index:end_index,:18]
        X_sets.append(x_set)
        y_set = dataset[start_index:end_index,18]
        Y_sets.append(y_set.astype(int))

    return X_sets, Y_sets


def import_vowel(split_pctgs):
    df = pd.read_csv('datasets/vowel.csv')
    df = df.drop(columns=['Id'])
    df['sex'][df['sex']=='Male'] = 1
    df['sex'][df['sex']=='Female'] = 0
    dataset = df.to_numpy()

    np.random.seed(0) #for reproducibility
    np.random.shuffle(dataset)
    n_samples = dataset.shape[0]

    cum_pctg = 0
    X_sets = []
    Y_sets = []
    le = LabelEncoder()

    for i,pctg in enumerate(split_pctgs):
        start_index = int(cum_pctg*n_samples)
        cum_pctg += pctg
        end_index = int(cum_pctg*n_samples)
        x_set = dataset[start_index:end_index,:11]
        y_set = dataset[start_index:end_index,11]
        if i==0:
            le.fit(list(set(y_set)))
        
        X_sets.append(x_set)
        Y_sets.append(le.transform(y_set))

    return X_sets, Y_sets


def import_sonar(split_pctgs):
    df = pd.read_csv('datasets/sonar.all-data.csv')
    df['mean'] = np.mean(df.drop(columns=['class']).to_numpy(),axis=1)
    df['std'] = np.std(df.drop(columns=['class']).to_numpy(),axis=1)
    np.random.seed(0) #for reproducibility
    df = df.sample(frac=1)
    dataset = df.drop(columns=['class']).to_numpy()
    labels = df['class'].to_numpy()

    n_samples = dataset.shape[0]
    cum_pctg = 0
    X_sets = []
    Y_sets = []
    le = LabelEncoder()

    for i,pctg in enumerate(split_pctgs):
        start_index = int(cum_pctg*n_samples)
        cum_pctg += pctg
        end_index = int(cum_pctg*n_samples)
        x_set = dataset[start_index:end_index]
        y_set = labels[start_index:end_index]
        if i==0:
            le.fit(list(set(y_set)))
        
        X_sets.append(x_set)
        Y_sets.append(le.transform(y_set))

    return X_sets, Y_sets

def import_satellite(split_pctgs):
    df_train = pd.read_csv('datasets/Satellite/Sat_train.csv')
    df_test = pd.read_csv('datasets/Satellite/Sat_test.csv')
    np.random.seed(0) #for reproducibility
    df_train = df_train.sample(frac=1)
    dataset = df_train.to_numpy()

    n_samples = dataset.shape[0]
    cum_pctg = 0
    X_sets = []
    Y_sets = []
    
    print("Last percentage ignored, test set is a separated set")

    if np.sum(split_pctgs[:-1]!=1 and split_pctgs[-1]!=0):
        print("Warning: specify split percentages that sum to 1 excluding the test set (last percentage)")

    for pctg in split_pctgs:
        start_index = int(cum_pctg*n_samples)
        cum_pctg += pctg
        end_index = int(cum_pctg*n_samples)
        x_set = dataset[start_index:end_index,:36]
        y_set = dataset[start_index:end_index,36]
        
        X_sets.append(x_set)
        Y_sets.append(y_set)

    X_test = df_test.to_numpy()[:,:36]
    Y_test = df_test.to_numpy()[:,36]

    X_sets.append(X_test)
    Y_sets.append(Y_test)

    return X_sets, Y_sets


def import_shuttle(split_pctgs):
    df = pd.read_csv('datasets/shuttle.csv',sep=' ')
    dataset = df.to_numpy()
    np.random.seed(0) #for reproducibility
    np.random.shuffle(dataset)

    n_samples = dataset.shape[0]
    cum_pctg = 0
    X_sets = []
    Y_sets = []

    for pctg in split_pctgs:
        start_index = int(cum_pctg*n_samples)
        cum_pctg += pctg
        end_index = int(cum_pctg*n_samples)
        x_set = dataset[start_index:end_index,:9]
        y_set = dataset[start_index:end_index,9]
        y_set = y_set - 1
        X_sets.append(x_set)
        Y_sets.append(y_set)

    return X_sets, Y_sets